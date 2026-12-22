package de.luma.gallery.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import de.luma.gallery.R
import de.luma.gallery.model.*

@Composable
fun MediaSortDialog(settings:AppSettings,onDismiss:()->Unit,onChange:(AppSettings)->Unit) {
    val strings=appStrings()
    AlertDialog(onDismissRequest=onDismiss,title={Text(strings.getString(R.string.sort_media))},text={
        Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState())) {
            MediaSort.entries.forEach {sort->
                TextButton(onClick={onChange(settings.copy(sort=sort,newestFirst=if(sort==settings.sort) settings.newestFirst else sort in listOf(MediaSort.DATE,MediaSort.SIZE,MediaSort.DURATION)));onDismiss()},modifier=Modifier.fillMaxWidth()) {
                    RadioButton(settings.sort==sort,onClick=null)
                    Text(strings.getString(sort.labelRes),Modifier.weight(1f).padding(start=8.dp))
                }
            }
            SettingSwitch(strings.getString(R.string.sort_descending),null,settings.newestFirst,true) {onChange(settings.copy(newestFirst=it))}
            SettingSwitch(strings.getString(R.string.group_by_day),null,settings.groupByDay,settings.sort==MediaSort.DATE) {onChange(settings.copy(groupByDay=it))}
        }
    },confirmButton={TextButton(onClick=onDismiss){Text(strings.getString(R.string.close))}})
}
