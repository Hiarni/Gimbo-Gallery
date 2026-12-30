package de.luma.gallery.data

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import de.luma.gallery.R
import de.luma.gallery.localization.requireMessage
import androidx.core.net.toUri
import kotlinx.coroutines.*
import java.util.Locale

enum class DocumentTransferPhase { SCANNING, COPYING, VERIFYING, REMOVING }
data class DocumentTransferProgress(val phase: DocumentTransferPhase, val completed: Int, val total: Int, val name: String)

internal class ResumableTransfer(private val context: Context, private val checkpoint: suspend (TransferTask) -> Unit) {
    private val tools = DocumentTools(context)
    private val resolver = context.contentResolver
    private var saved = 0L
    private var pending = false
    private val listings = HashMap<String, Set<String>>()
    private suspend fun save(task: TransferTask, force: Boolean) {
        val now = android.os.SystemClock.elapsedRealtime()
        if (force || now - saved >= 2000) { pending = false; checkpoint(task); saved = now } else pending = true
    }
    private suspend fun childIds(parent: String) = listings.getOrPut(parent) { tools.children(Uri.parse(parent)).mapTo(HashSet()) { DocumentsContract.getDocumentId(it.uri) } }
    suspend fun run(task: TransferTask, progress: suspend (DocumentTransferProgress) -> Unit) {
        listings.clear(); moved.clear(); dates.clear()
        try { transfer(task, progress) } catch (e: Throwable) { if (pending) withContext(NonCancellable) { runCatching { checkpoint(task) } }; throw e }
        // Auch nach Pause oder Fehler: was schon gelöscht ist, liegt nur noch unter der neuen ID
        finally { if (task.move) withContext(NonCancellable + Dispatchers.IO) { runCatching { record(task) } } }
        if (pending) save(task, true)
    }
    private suspend fun record(task: TransferTask): Boolean {
        val ids = movedIds(task); MovedDates(context).record(dates, ids.keys); MovedMedia(context).record(ids)
        return ids.isNotEmpty()
    }
    // Vor dem Verwerfen: schon gelöschte Originale kennt nur noch der Auftrag, auch die beim Prozessende eben gelöschte
    internal suspend fun remember(task: TransferTask): Boolean = withContext(Dispatchers.IO) { runCatching {
        // Nicht abfragbar (Karte gezogen) heißt unbekannt, die sicher gelöschten zählen trotzdem
        task.nodes.forEach { node -> if (node.deleting && !node.removed && node.media != null && runCatching { tools.find(Uri.parse(node.source)) == null }.getOrDefault(false)) node.removed = true }
        record(task)
    }.getOrDefault(false) }
    private val moved = HashMap<String, String>()
    private val dates = HashMap<String, Pair<Long, String>>()
    private fun resolve(node: TransferNode): Boolean {
        val old = node.media ?: return true
        moved[old] = libraryId(context, (node.target ?: return true).toUri(), node.mime.startsWith("video/")) ?: return false
        if (node.date > 0) moved.getValue(old).let { new -> keptDate(context, new, node.date, node.targetName ?: node.name)?.let { dates[new] = it } }
        return true
    }
    // Das meiste ist schon beim Löschen zugeordnet. Eben geschriebene Kopien liest Android kurz verzögert ein; Ziele außerhalb der Bibliothek
    // (Cloud) bekommen nie eine ID: deshalb jede einmal und dann höchstens zwei Sekunden lang erneut, so lange lässt sich nicht pausieren
    private suspend fun movedIds(task: TransferTask): Map<String, String> {
        val open = task.nodes.filter { it.removed && it.media != null && it.media !in moved }.toMutableList()
        open.removeAll(::resolve)
        val end = android.os.SystemClock.elapsedRealtime() + 2000
        while (open.isNotEmpty()) {
            if (android.os.SystemClock.elapsedRealtime() + 400 >= end) break
            delay(400)
            open.removeAll { android.os.SystemClock.elapsedRealtime() < end && resolve(it) }
        }
        return moved
    }
    private suspend fun transfer(task: TransferTask, progress: suspend (DocumentTransferProgress) -> Unit) = withContext(Dispatchers.IO) {
        if (task.sourceParent == null) {
            val sourceUri = Uri.parse(task.source)
            val root = tools.root(sourceUri)
            if (DocumentsContract.getDocumentId(root) != DocumentsContract.getDocumentId(sourceUri)) {
                suspend fun locate(parent: Uri, depth: Int, seen: MutableSet<String>): String? {
                    requireMessage(depth <= 32 && seen.size < 5000 && seen.add(DocumentsContract.getDocumentId(parent)), R.string.folder_transfer_too_large)
                    val children = tools.children(parent)
                    if (children.any { DocumentsContract.getDocumentId(it.uri) == DocumentsContract.getDocumentId(sourceUri) }) return parent.toString()
                    for (child in children.filter { it.directory }) locate(child.uri, depth+1, seen)?.let { return it }
                    return null
                }
                task.sourceParent = locate(root,0,mutableSetOf())
                requireMessage(task.sourceParent != null, R.string.copy_source_changed)
            }
            requireMessage(!task.move || task.sourceParent != null, R.string.provider_action_unsupported)
            checkpoint(task)
        }
        // Schon im Zielordner: sonst entstünde eine „(2)“ und das Original würde gelöscht
        if (task.move && task.nodes.isEmpty() && Uri.parse(task.sourceParent).let { from -> val to = Uri.parse(task.destination)
            from.authority == to.authority && DocumentsContract.getDocumentId(from) == DocumentsContract.getDocumentId(to) }) return@withContext
        if (task.nodes.isEmpty()) {
            val seen = mutableSetOf<String>()
            suspend fun visit(entry: DocumentEntry, parent: Int, depth: Int) {
                ensureActive(); requireMessage(depth <= 32 && task.nodes.size < 5000, R.string.folder_transfer_too_large)
                requireMessage(seen.add(DocumentsContract.getDocumentId(entry.uri)), R.string.folder_transfer_unsupported)
                storedName(entry.name)
                requireMessage(entry.flags and DocumentsContract.Document.FLAG_VIRTUAL_DOCUMENT == 0 && (!task.move || entry.deletable), R.string.provider_action_unsupported)
                val index = task.nodes.size
                task.nodes += TransferNode(entry.uri.toString(), parent, entry.name, entry.mime, entry.flags)
                if (entry.directory) for (child in tools.children(entry.uri)) visit(child, index, depth + 1)
            }
            progress(DocumentTransferProgress(DocumentTransferPhase.SCANNING, 0, 0, ""))
            visit(tools.describe(Uri.parse(task.source)), -1, 0)
            requireMessage(Uri.parse(task.source).authority != Uri.parse(task.destination).authority || task.nodes.none {
                DocumentsContract.getDocumentId(Uri.parse(it.source)) == DocumentsContract.getDocumentId(Uri.parse(task.destination))
            }, R.string.folder_target_inside_source)
            checkpoint(task)
        }
        val parent = tools.describe(Uri.parse(task.destination))
        requireMessage(parent.directory && parent.canCreate, R.string.provider_action_unsupported)
        val targets = HashMap<Uri, List<DocumentEntry>>()
        // In diesem Lauf kopiert und gleich danach geprüft: die Prüfung unten liest sie nicht noch einmal ganz
        val fresh = HashSet<Int>()
        for ((index, node) in task.nodes.withIndex()) {
            ensureActive()
            progress(DocumentTransferProgress(DocumentTransferPhase.COPYING, index, task.nodes.size, node.name))
            // Kopieren: was inzwischen gelöscht wurde, auslassen und am Ende melden, sonst scheiterte jede Wiederaufnahme daran
            if (!task.move && node.parent >= 0 && node.hash == null && (node.skipped || task.nodes[node.parent].skipped || (node.target == null || !node.directory) && !exists(task, index) && tools.find(Uri.parse(node.source)) == null)) {
                if (!node.skipped) withContext(NonCancellable) {
                    // Ohne Quelle kann die Kopie die einzige sein (fertig, aber noch nicht vermerkt): nur eine leere löschen
                    node.target?.let { partial -> runCatching { if (tools.find(Uri.parse(partial))?.size == 0L) DocumentsContract.deleteDocument(resolver, Uri.parse(partial)) } }
                    node.target = null; node.skipped = true; save(task, false)
                }
                continue
            }
            // Verschieben: eine in der Pause gelöschte Quelle vor dem Anlegen melden, statt mit leerer Datei im Ziel an einem Lesefehler zu scheitern
            if (task.move && !task.verified && node.hash == null) requireMessage(exists(task, index), R.string.folder_source_changed)
            val destination = if (node.parent < 0) Uri.parse(task.destination) else Uri.parse(requireNotNull(task.nodes[node.parent].target))
            if (node.target == null) {
                requireMessage(!task.verified, R.string.copy_verification_failed)
                val listed = targets.getOrPut(destination) { tools.children(destination) }
                if (node.targetName == null) {
                    // Namen aller Geschwister auf einmal vergeben und sichern: ein Journal je Ordner statt je Datei.
                    // Nach einem Abbruch findet der nächste Lauf eine schon angelegte Datei unter diesem Namen wieder.
                    val siblings = task.nodes.filter { it.parent == node.parent }
                    val existing = (listed.map { it.name } + siblings.mapNotNull { it.targetName }).mapTo(mutableSetOf()) { it.lowercase(Locale.ROOT) }
                    for (sibling in siblings) if (sibling.target == null && sibling.targetName == null) {
                        sibling.targetName = DocumentTools.freeName(sibling.name, existing).also { existing += it.lowercase(Locale.ROOT) }
                    }
                    requireMessage(existing.size <= 5000, R.string.folder_too_large)
                    withContext(NonCancellable) { save(task, true) }
                }
                val planned = requireNotNull(node.targetName)
                // Nie eine Datei übernehmen, die schon einem anderen Eintrag gehört (Anbieter hat dessen Namen geändert); Ordner gleicher Art
                // übernehmen, eine Datei nur, wenn sie ein Anfang der Quelle ist
                val created = listed.firstOrNull { entry -> entry.name == planned && entry.directory == node.directory && task.nodes.none { it.target == entry.uri.toString() } &&
                    (node.directory || tools.isPartialCopy(entry, Uri.parse(node.source))) }?.uri ?: requireNotNull(DocumentsContract.createDocument(resolver, destination, node.mime, planned))
                node.target = created.toString(); node.targetName = tools.describe(created).name
                if (listed.none { it.uri == created }) targets[destination] = listed + DocumentEntry(created, node.targetName!!, node.mime, 0)
                // Ändert der Anbieter den Namen, fände ein Neustart die Datei nicht wieder: dann sofort sichern
                withContext(NonCancellable) { save(task, node.targetName != planned) }
            }
            val target = Uri.parse(node.target)
            val current = tools.describe(target)
            // Den Typ leitet jeder Anbieter selbst aus der Endung ab: er darf abweichen, den Inhalt sichert die Prüfsumme
            requireMessage(current.directory == node.directory && current.name == node.targetName && targets.getOrPut(destination) { tools.children(destination) }.any { it.uri == target }, R.string.copy_verification_failed)
            if (!node.directory && node.hash == null) {
                requireMessage(!task.verified && !node.deleting, R.string.copy_verification_failed)
                val reported = checkSource(task, node)

                // Prüfsumme der Quelle beim Kopieren bilden, wie DocumentTools.copyVerified: ein Lesedurchgang weniger
                val expected = resolver.openInputStream(Uri.parse(node.source))?.use { input ->
                    resolver.openOutputStream(target, "wt")?.use { output -> hashWhileActive(input, output).also { if (task.move) syncToDisk(output) } } ?: throw java.io.IOException()
                } ?: throw java.io.IOException()
                requireMessage(tools.fingerprint(target) == expected, R.string.copy_verification_failed)
                // Wuchs oder schrumpfte die Quelle während des Lesens, wäre die Kopie ein Zwischenstand; beim Fortsetzen wird neu kopiert.
                // Verglichen wird gemeldete mit gemeldeter Größe: manche Anbieter melden dauerhaft eine andere Größe als den Inhalt
                val now = tools.describe(Uri.parse(node.source)).size
                requireMessage(now < 0 || reported < 0 || now == reported, R.string.copy_source_changed)
                // Beim Verschieben wird danach die Quelle gelöscht: dort muss auch die gelesene Länge passen, sonst ginge ein abgeschnittener Rest verloren
                requireMessage(!task.move || now < 0 || now == expected.size, R.string.copy_source_changed)
                node.size = expected.size; node.hash = expected.sha256
                fresh += index
                withContext(NonCancellable) { save(task, false) }
            }
        }
        for ((index, node) in task.nodes.withIndex()) {
            progress(DocumentTransferProgress(DocumentTransferPhase.VERIFYING, index, task.nodes.size, node.name))
            if (node.skipped) continue
            verifyTarget(node, index !in fresh)
            // Kopieren: geprüft ist die Kopie; was danach mit der Quelle geschieht, ändert an ihr nichts
            if (!task.move) continue
            if (!node.removed) {
                if (!exists(task, index)) {
                    requireMessage(node.deleting && task.verified, R.string.copy_source_changed)


                    val reparented = tools.find(Uri.parse(node.source))
                    requireMessage(reparented == null, R.string.folder_source_changed)
                    node.removed = true; save(task, false)
                } else { checkSource(task, node); if (!node.directory && index !in fresh) verifySource(node) }
            }
        }

        if (task.move) for ((index, node) in task.nodes.withIndex()) if (node.directory && !node.removed) {
            val expected = task.nodes.filter { it.parent == index && !it.removed }.map { DocumentsContract.getDocumentId(Uri.parse(it.source)) }.toSet()
            requireMessage(tools.children(Uri.parse(node.source)).map { DocumentsContract.getDocumentId(it.uri) }.toSet() == expected, R.string.folder_source_changed)
        }
        task.verified = true
        // Löschabsicht für alle auf einmal sichern statt vor jeder Datei: fehlt eine Quelle nach einem Abbruch, gilt sie nur
        // als gelöscht, weil ihre Kopie oben schon geprüft wurde
        val known = MovedDates(context).all()
        if (task.move) task.nodes.forEach { if (!it.removed) {
            ensureActive()
            it.deleting = true
            if (it.mime.startsWith("image/") || it.mime.startsWith("video/")) {
                it.media = libraryId(context, it.source.toUri(), it.mime.startsWith("video/"))
                it.media?.let { id -> it.date = listOfNotNull(libraryDate(context, id.toUri()), known[id]?.takeIf { old -> old.second == it.name }?.first).minOrNull() ?: 0 }
            }
        } }
        save(task, true)
        if (task.move) for ((index, node) in task.nodes.withIndex().toList().asReversed()) {
            if (node.removed) continue
            progress(DocumentTransferProgress(DocumentTransferPhase.REMOVING, task.nodes.count { it.removed }, task.nodes.size, node.name))
            verifyTarget(node); checkSource(task, node)
            if (node.directory) requireMessage(tools.children(Uri.parse(node.source)).isEmpty(), R.string.folder_source_changed)
            else verifySource(node)
            ensureActive()
            withContext(NonCancellable) {
                // Journale älterer Versionen haben die Absicht noch nicht vorgemerkt
                if (!node.deleting) { node.deleting = true; save(task, true) }
                requireMessage(DocumentsContract.deleteDocument(resolver, Uri.parse(node.source)), R.string.folder_delete_failed)
                node.removed = true; save(task, false)
            }
            resolve(node)
        }
    }
    private suspend fun exists(task: TransferTask, index: Int): Boolean {
        val node = task.nodes[index]
        val parent = if (node.parent >= 0) {
            if (!exists(task, node.parent)) return false
            task.nodes[node.parent].source
        } else task.sourceParent
        return if (parent == null) tools.find(Uri.parse(node.source)) != null else DocumentsContract.getDocumentId(Uri.parse(node.source)) in childIds(parent)
    }
    private suspend fun verifyTarget(node: TransferNode, content: Boolean = true) {
        val target = tools.describe(Uri.parse(requireNotNull(node.target)))
        requireMessage(target.name == node.targetName && target.directory == node.directory, R.string.copy_verification_failed)
        if (!node.directory && content) requireMessage(tools.fingerprint(target.uri) == DocumentTools.Fingerprint(node.size, requireNotNull(node.hash)), R.string.copy_verification_failed)
    }
    private suspend fun verifySource(node: TransferNode) {
        requireMessage(tools.fingerprint(Uri.parse(node.source)) == DocumentTools.Fingerprint(node.size, requireNotNull(node.hash)), R.string.copy_source_changed)
    }
    private suspend fun checkSource(task: TransferTask, node: TransferNode): Long {
        val current = tools.describe(Uri.parse(node.source))
        requireMessage(current.name == node.name && current.mime == node.mime && (!task.move || current.deletable), R.string.copy_source_changed)
        val parent = if (node.parent >= 0) task.nodes[node.parent].source else task.sourceParent
        if (parent != null) requireMessage(DocumentsContract.getDocumentId(current.uri) in childIds(parent), R.string.folder_source_changed)
        return current.size
    }
}
