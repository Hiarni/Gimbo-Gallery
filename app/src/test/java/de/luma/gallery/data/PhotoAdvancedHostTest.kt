package de.luma.gallery.data

import android.graphics.*
import android.net.Uri
import de.luma.gallery.model.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[29])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PhotoAdvancedHostTest {
    @Test fun lassoBrushInversionAndRangesRoundTripAndSelectActualPixels(){
        val points=listOf(MarkupPoint(.2f,.2f),MarkupPoint(.8f,.2f),MarkupPoint(.8f,.8f),MarkupPoint(.2f,.8f))
        val lasso=PhotoMask("lasso",MaskShape.FREEHAND,width=1f,height=1f,feather=0f,points=points)
        assertEquals(1f,lasso.weight(.5f,.5f),0f);assertEquals(0f,lasso.weight(.1f,.5f),0f)
        assertEquals(0f,lasso.copy(inverted=true).weight(.5f,.5f),0f)
        val brush=lasso.copy(shape=MaskShape.BRUSH,points=listOf(MarkupPoint(.2f,.5f),MarkupPoint(.8f,.5f)),brushSize=.1f)
        assertEquals(1f,brush.weight(.5f,.5f),0f);assertEquals(0f,brush.weight(.5f,.6f),0f)
        val luma=PhotoMask("luma",MaskShape.LUMINANCE,rangeStart=.6f,rangeEnd=1f,feather=0f)
        assertEquals(1f,luma.weight(.5f,.5f,Color.WHITE),0f);assertEquals(0f,luma.weight(.5f,.5f,Color.BLACK),0f)
        val hue=PhotoMask("hue",MaskShape.COLOR,rangeStart=.25f,rangeEnd=.4f,feather=0f)
        assertEquals(1f,hue.weight(.5f,.5f,Color.GREEN),0f);assertEquals(0f,hue.weight(.5f,.5f,Color.RED),0f)
        val recipe=PhotoRecipe(masks=listOf(lasso,brush.copy(id="brush"),luma,hue))
        assertEquals(recipe,RecipeJson.readPhoto(RecipeJson.photo(recipe)))
        assertEquals(PhotoRecipe(),RecipeJson.readPhoto("{\"version\":6}"))
        assertTrue(runCatching{PhotoMask("bad",points=List(257){MarkupPoint(.5f,.5f)})}.isFailure)
    }
    // Dünner Reparieren-Strich quer übers Bild: in Stücke geteilt, deren Rechteck in den Speicher passt, lückenlos von Anfang bis Ende
    @Test fun aLongThinRepairStrokeIsSplitIntoPiecesThatFit() {
        val mark=PhotoMarkup("line",MarkupKind.INPAINT,listOf(MarkupPoint(.1f,.1f),MarkupPoint(.9f,.9f)),width=.004f)
        val budget=1_000_000L
        val pieces=PhotoInpaintRenderer.pieces(mark,4000,3000,budget)
        assertTrue(pieces.size>1)
        val pad=3000*mark.width+16
        pieces.forEach { p -> assertTrue(((p.right-p.left)*4000+pad).toDouble()*((p.bottom-p.top)*3000+pad)<budget) }
        assertEquals(MarkupPoint(.1f,.1f),pieces.first().points.first());assertEquals(MarkupPoint(.9f,.9f),pieces.last().points.last())
        pieces.zipWithNext { a,b -> assertEquals(a.points.last(),b.points.first()) }
        // Was in ein Stück passt, bleibt genau der alte Strich
        assertEquals(listOf(mark),PhotoInpaintRenderer.pieces(mark,400,300,budget))
    }
    // Stückweise repariert: an den Stoßstellen der Stücke darf vom Strich nichts übrig bleiben
    @Test fun aRepairInPiecesLeavesNoSeamAtTheJoins() {
        val bitmap = Bitmap.createBitmap(400, 40, Bitmap.Config.ARGB_8888); bitmap.eraseColor(Color.rgb(30, 160, 70))
        Canvas(bitmap).drawRect(10f, 19f, 390f, 22f, Paint().apply { color = Color.RED })
        val mark = PhotoMarkup("wire", MarkupKind.INPAINT, listOf(MarkupPoint(10 / 400f, .5f), MarkupPoint(390 / 400f, .5f)), width = .15f)
        assertTrue(PhotoInpaintRenderer.pieces(mark, 400, 40, 3300).size > 3)
        PhotoInpaintRenderer.draw(bitmap, mark, {}, budget = 3300)
        val reddest = (0 until 400).flatMap { x -> (15 until 26).map { y -> bitmap.getPixel(x, y) } }.maxOf { Color.red(it) - Color.green(it) }
        assertTrue("$reddest", reddest < -125)
    }
    // Halbe Deckkraft: an den Stoßstellen darf der Strich nicht doppelt wirken
    @Test fun aHalfTransparentRepairInPiecesIsEvenAtTheJoins() {
        val bitmap = Bitmap.createBitmap(400, 40, Bitmap.Config.ARGB_8888); bitmap.eraseColor(Color.rgb(30, 160, 70))
        Canvas(bitmap).drawRect(0f, 19f, 400f, 22f, Paint().apply { color = Color.RED })
        val mark = PhotoMarkup("wire", MarkupKind.INPAINT, listOf(MarkupPoint(10 / 400f, .5f), MarkupPoint(390 / 400f, .5f)), width = .15f, opacity = .5f)
        assertTrue(PhotoInpaintRenderer.pieces(mark, 400, 40, 3300).size > 3)
        PhotoInpaintRenderer.draw(bitmap, mark, {}, budget = 3300)
        val reds = (20 until 380).map { Color.red(bitmap.getPixel(it, 20)) }
        assertTrue("${reds.min()}..${reds.max()}", reds.max() - reds.min() < 12)
        // Großer Export: derselbe Strich über das Zwischenbild auf der Platte
        val file = File.createTempFile("repair", ".argb", RuntimeEnvironment.getApplication().cacheDir)
        val fresh = Bitmap.createBitmap(400, 40, Bitmap.Config.ARGB_8888); fresh.eraseColor(Color.rgb(30, 160, 70))
        Canvas(fresh).drawRect(0f, 19f, 400f, 22f, Paint().apply { color = Color.RED })
        try { DiskRaster(file, 400, 40).use { raster -> raster.write(fresh, 0, 0); DiskPhotoLayers.inpaint(raster, mark, {}, budget = 3300)
            assertEquals((0 until 400).map { bitmap.getPixel(it, 20) }, raster.row(20).toList()) } } finally { file.delete() }
    }
    // Strich, der sich selbst kreuzt: auch an der Kreuzung nur einmal mischen
    @Test fun aHalfTransparentRepairCrossingItselfIsNotAppliedTwice() {
        val bitmap = Bitmap.createBitmap(200, 200, Bitmap.Config.ARGB_8888); bitmap.eraseColor(Color.rgb(30, 160, 70))
        Canvas(bitmap).drawRect(96f, 96f, 104f, 104f, Paint().apply { color = Color.RED })
        val mark = PhotoMarkup("cross", MarkupKind.INPAINT, listOf(MarkupPoint(.1f, .5f), MarkupPoint(.9f, .5f), MarkupPoint(.9f, .1f), MarkupPoint(.5f, .1f), MarkupPoint(.5f, .9f)), width = .08f, opacity = .5f)
        assertTrue(PhotoInpaintRenderer.pieces(mark, 200, 200, 6000).size > 3)
        PhotoInpaintRenderer.draw(bitmap, mark, {}, budget = 6000)
        val red = Color.red(bitmap.getPixel(100, 100)); assertTrue("$red", red in 130..155)
    }
    // Objekt breiter als der Pinsel, erst umfahren, dann ausgefüllt: spätere Stücke dürfen nicht aus halb gemischten Nachbarn füllen
    @Test fun aHalfTransparentRepairInSeveralPassesFillsFromCleanSurroundings() {
        fun picture() = Bitmap.createBitmap(200, 200, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(30, 160, 70))
            Canvas(this).drawRect(80f, 80f, 120f, 120f, Paint().apply { color = Color.RED }) }
        val mark = PhotoMarkup("passes", MarkupKind.INPAINT, listOf(MarkupPoint(.1f, .45f), MarkupPoint(.9f, .45f), MarkupPoint(.9f, .85f), MarkupPoint(.1f, .85f),
            MarkupPoint(.1f, .55f), MarkupPoint(.9f, .55f)), width = .1f, opacity = .5f)
        assertTrue(PhotoInpaintRenderer.pieces(mark, 200, 200, 6000).size > 3)
        val bitmap = picture(); PhotoInpaintRenderer.draw(bitmap, mark, {}, budget = 6000)
        val file = File.createTempFile("repair", ".argb", RuntimeEnvironment.getApplication().cacheDir)
        val disk = try { DiskRaster(file, 200, 200).use { raster -> raster.write(picture(), 0, 0); DiskPhotoLayers.inpaint(raster, mark, {}, budget = 6000); raster.read(0, 0, 200, 200) } } finally { file.delete() }
        for (result in listOf(bitmap, disk)) for (y in 104..116) { val red = Color.red(result.getPixel(100, y)); assertTrue("$y: $red", red in 125..160) }
        // Volle Deckkraft: vom Objekt bleibt nichts
        val full = picture(); PhotoInpaintRenderer.draw(full, mark.copy(opacity = 1f), {}, budget = 6000)
        for (y in 82..118) { val color = full.getPixel(100, y); assertTrue("$y: ${Color.red(color)}", Color.red(color) < 45) }
        assertTrue(file.parentFile!!.listFiles()!!.none { it.extension == "mix" })
    }
    @Test fun repairUsesTheSurroundingsWithoutSamplePointAndKeepsOtherPixels(){
        val source=Bitmap.createBitmap(160,120,Bitmap.Config.ARGB_8888);source.eraseColor(Color.rgb(30,160,70))
        val canvas=Canvas(source);canvas.drawCircle(80f,60f,3f,Paint().apply{color=Color.RED})
        val mark=PhotoMarkup("repair",MarkupKind.INPAINT,listOf(MarkupPoint(.5f,.5f)),width=.1f)
        val result=PhotoEngine.render(source,PhotoRecipe(markups=listOf(mark)))
        try {assertEquals(Color.rgb(30,160,70),result.getPixel(80,60));assertEquals(Color.RED,source.getPixel(80,60));assertEquals(source.getPixel(10,10),result.getPixel(10,10))} finally {source.recycle();result.recycle()}
    }
    @Test fun streamingPngPreservesAlphaAndStreamingJpegIsDecodableWithCorrectDimensions(){
        val context=RuntimeEnvironment.getApplication();val file=File.createTempFile("raster-test",".argb",context.cacheDir)
        val bitmap=Bitmap.createBitmap(137,131,Bitmap.Config.ARGB_8888)
        for(y in 0 until bitmap.height)for(x in 0 until bitmap.width)bitmap.setPixel(x,y,Color.argb(if(x<20)128 else 255,x*255/136,y*255/130,40))
        try {DiskRaster(file,137,131).use{raster->raster.write(bitmap,0,0)
            val png=ByteArrayOutputStream();RasterEncoders.png(raster,png){};val decoded=BitmapFactory.decodeByteArray(png.toByteArray(),0,png.size())
            assertNotNull(decoded);assertEquals(137,decoded.width);assertEquals(bitmap.getPixel(5,5),decoded.getPixel(5,5));assertEquals(bitmap.getPixel(136,130),decoded.getPixel(136,130));decoded.recycle()
            for(quality in listOf(60,95,100)){val jpg=ByteArrayOutputStream();RasterEncoders.jpeg(raster,quality,jpg){};val image=BitmapFactory.decodeByteArray(jpg.toByteArray(),0,jpg.size())
                assertNotNull(image);assertEquals(137,image.width);assertEquals(131,image.height);assertEquals(255,Color.alpha(image.getPixel(5,5)));assertTrue(abs(Color.red(image.getPixel(100,100))-Color.red(bitmap.getPixel(100,100)))<12);image.recycle()}
        }}finally{bitmap.recycle();file.delete()}
    }
    // Ein einzelner Schreibaufruf je Byte macht 200-MP-Exporte über MediaStore minutenlang: der Kodierer muss puffern
    @Test fun streamingJpegWritesInBlocksNotBytes(){
        val context=RuntimeEnvironment.getApplication();val file=File.createTempFile("raster-calls",".argb",context.cacheDir)
        val bitmap=Bitmap.createBitmap(256,256,Bitmap.Config.ARGB_8888)
        for(y in 0 until 256)for(x in 0 until 256)bitmap.setPixel(x,y,Color.rgb((x*7+y*13)%256,(x*x+y)%256,(y*y)%256))
        var calls=0;var bytes=0
        val counting=object:java.io.OutputStream(){
            override fun write(b:Int){calls++;bytes++}
            override fun write(b:ByteArray,off:Int,len:Int){calls++;bytes+=len}
        }
        try {DiskRaster(file,256,256).use{raster->raster.write(bitmap,0,0);RasterEncoders.jpeg(raster,95,counting){}}
            assertTrue("$calls Aufrufe für $bytes Bytes",bytes>10_000 && calls<bytes/100)
        }finally{bitmap.recycle();file.delete()}
    }
    @Test fun tiledGeometryMasksSharpnessAndGlobalTextMatchWholeBitmapAcrossTileBoundaries()=runBlocking{
        val context=RuntimeEnvironment.getApplication();val file=File.createTempFile("tile-source",".png",context.cacheDir)
        val bitmap=Bitmap.createBitmap(321,273,Bitmap.Config.ARGB_8888)
        for(y in 0 until bitmap.height)for(x in 0 until bitmap.width)bitmap.setPixel(x,y,Color.rgb(x*255/320,y*255/272,70))
        file.outputStream().use{bitmap.compress(Bitmap.CompressFormat.PNG,100,it)}
        val source=GalleryMedia("source",Uri.fromFile(file),"Test.png","",0)
        val recipe=PhotoRecipe(quarterTurns=1,flipHorizontal=true,exposure=.3f,sharpness=.4f,
            masks=listOf(PhotoMask("mask",exposure=.5f)),texts=listOf(PhotoText("caption","Across tiles",size=.12f)))
        val expected=PhotoEngine.render(bitmap,recipe)
        val output=ByteArrayOutputStream()
        try {TiledPhotoExporter(context, ::nativeRegions, block=128).render(source,recipe,PhotoExportOptions(PhotoFormat.PNG,8192),output)
            val actual=BitmapFactory.decodeByteArray(output.toByteArray(),0,output.size())
            try {assertEquals(expected.width,actual.width);assertEquals(expected.height,actual.height)
                for(y in listOf(0,20,126,127,128,129,250,320))for(x in listOf(0,20,126,127,128,129,250)){if(x>=actual.width || y>=actual.height)continue;val a=actual.getPixel(x,y);val e=expected.getPixel(x,y)
                    assertTrue("$x,$y: $a / $e",abs(Color.red(a)-Color.red(e))<=3 && abs(Color.green(a)-Color.green(e))<=3 && abs(Color.blue(a)-Color.blue(e))<=3)}
            }finally{actual.recycle()}
            assertTrue(context.cacheDir.listFiles()!!.none{it.name.startsWith("luma_tile_")})
        }finally{file.delete();expected.recycle();bitmap.recycle()}
    }
    @Test fun tiledPixelationAndInpaintingReadAcrossTileEdges()=runBlocking{
        val context=RuntimeEnvironment.getApplication();val file=File.createTempFile("tile-source",".png",context.cacheDir)
        val bitmap=Bitmap.createBitmap(300,200,Bitmap.Config.ARGB_8888);bitmap.eraseColor(Color.GREEN)
        Canvas(bitmap).drawCircle(128f,100f,2f,Paint().apply{color=Color.RED})
        file.outputStream().use{bitmap.compress(Bitmap.CompressFormat.PNG,100,it)}
        val source=GalleryMedia("source",Uri.fromFile(file),"Test.png","",0)
        val recipe=PhotoRecipe(markups=listOf(PhotoMarkup("repair",MarkupKind.INPAINT,listOf(MarkupPoint(128/300f,.5f)),width=.08f)))
        val output=ByteArrayOutputStream()
        try{TiledPhotoExporter(context, ::nativeRegions, block=128).render(source,recipe,PhotoExportOptions(PhotoFormat.PNG,8192),output)
            val actual=BitmapFactory.decodeByteArray(output.toByteArray(),0,output.size());try{assertEquals(Color.GREEN,actual.getPixel(128,100));assertEquals(Color.GREEN,actual.getPixel(127,100));assertEquals(Color.GREEN,actual.getPixel(129,100))}finally{actual.recycle()}
        }finally{file.delete();bitmap.recycle()}
    }
    @Test fun tiledPixelationTextAndMarkupOnlyChangeTheirRegionAndMatchPreview()=runBlocking{
        val context=RuntimeEnvironment.getApplication();val file=File.createTempFile("tile-source",".png",context.cacheDir)
        val bitmap=Bitmap.createBitmap(300,200,Bitmap.Config.ARGB_8888)
        for(y in 0 until bitmap.height)for(x in 0 until bitmap.width)bitmap.setPixel(x,y,Color.rgb((x*7+y*3)%256,(x*2+y*5)%256,if(x<150)40 else 220))
        file.outputStream().use{bitmap.compress(Bitmap.CompressFormat.PNG,100,it)}
        val recipe=PhotoRecipe(texts=listOf(PhotoText("corner","Hi",x=.1f,y=.1f,size=.05f)),
            markups=listOf(PhotoMarkup("pixel",MarkupKind.PIXELATE,listOf(MarkupPoint(.35f,.3f),MarkupPoint(.55f,.7f)),blockSize=.05f),
                PhotoMarkup("box",MarkupKind.RECTANGLE,listOf(MarkupPoint(.854f,.85f),MarkupPoint(.97f,1f)),width=.02f)))
        val expected=PhotoEngine.render(bitmap,recipe);val output=ByteArrayOutputStream()
        try{TiledPhotoExporter(context, ::nativeRegions, block=128).render(GalleryMedia("source",Uri.fromFile(file),"Test.png","",0),recipe,PhotoExportOptions(PhotoFormat.PNG,8192),output)
            val actual=BitmapFactory.decodeByteArray(output.toByteArray(),0,output.size())
            try{var changed=0
                for(y in 0 until 200)for(x in 0 until 300){val a=actual.getPixel(x,y);val e=expected.getPixel(x,y);if(e!=bitmap.getPixel(x,y))changed++
                    assertTrue("$x,$y: ${Integer.toHexString(a)} / ${Integer.toHexString(e)}",abs(Color.red(a)-Color.red(e))<=3 && abs(Color.green(a)-Color.green(e))<=3 && abs(Color.blue(a)-Color.blue(e))<=3)}
                assertTrue(changed>3000);assertEquals(bitmap.getPixel(10,190),actual.getPixel(10,190));assertEquals(bitmap.getPixel(250,20),actual.getPixel(250,20))
            }finally{actual.recycle()}
        }finally{file.delete();expected.recycle();bitmap.recycle()}
    }
    @Test fun tiledExportHonorsExifOrientationAndDownsamplesLargeSources()=runBlocking{
        val context=RuntimeEnvironment.getApplication();val recipe=PhotoRecipe(exposure=.2f)
        val bitmap=Bitmap.createBitmap(300,200,Bitmap.Config.ARGB_8888)
        for(y in 0 until bitmap.height)for(x in 0 until bitmap.width)bitmap.setPixel(x,y,Color.rgb(x*255/299,y*255/199,70))
        val jpeg=File.createTempFile("tile-exif",".jpg",context.cacheDir);jpeg.outputStream().use{bitmap.compress(Bitmap.CompressFormat.JPEG,100,it)}
        androidx.exifinterface.media.ExifInterface(jpeg).apply{setAttribute(androidx.exifinterface.media.ExifInterface.TAG_ORIENTATION,androidx.exifinterface.media.ExifInterface.ORIENTATION_TRANSPOSE.toString());saveAttributes()}
        val raw=BitmapFactory.decodeFile(jpeg.path)
        val transposed=Bitmap.createBitmap(raw.height,raw.width,Bitmap.Config.ARGB_8888)
        for(y in 0 until raw.height)for(x in 0 until raw.width)transposed.setPixel(y,x,raw.getPixel(x,y))
        val large=Bitmap.createBitmap(2700,1800,Bitmap.Config.ARGB_8888);Canvas(large).drawBitmap(bitmap,null,Rect(0,0,2700,1800),Paint(Paint.FILTER_BITMAP_FLAG))
        val png=File.createTempFile("tile-large",".png",context.cacheDir);png.outputStream().use{large.compress(Bitmap.CompressFormat.PNG,100,it)}
        val cases=listOf(Triple(jpeg,8192,PhotoEngine.render(transposed,recipe)),Triple(png,1280,PhotoEngine.render(Bitmap.createScaledBitmap(large,1280,853,true),recipe)))
        try{for((file,maxEdge,expected) in cases){val output=ByteArrayOutputStream()
            TiledPhotoExporter(context, ::nativeRegions).render(GalleryMedia("source",Uri.fromFile(file),file.name,"",0),recipe,PhotoExportOptions(PhotoFormat.PNG,maxEdge),output)
            val actual=BitmapFactory.decodeByteArray(output.toByteArray(),0,output.size())
            try{assertEquals(expected.width,actual.width);assertEquals(expected.height,actual.height)
                for(y in 2 until actual.height-2 step 7)for(x in 2 until actual.width-2 step 7){val a=actual.getPixel(x,y);val e=expected.getPixel(x,y)
                    assertTrue("${file.name} $x,$y: ${Integer.toHexString(a)} / ${Integer.toHexString(e)}",abs(Color.red(a)-Color.red(e))<=4 && abs(Color.green(a)-Color.green(e))<=4 && abs(Color.blue(a)-Color.blue(e))<=4)}
            }finally{actual.recycle()}
        }}finally{jpeg.delete();png.delete();cases.forEach{it.third.recycle()};listOf(bitmap,raw,transposed,large).forEach{it.recycle()}}
    }
    @Test fun cancellationLeavesNoTemporaryImages()=runBlocking{
        val context=RuntimeEnvironment.getApplication();val file=File.createTempFile("tile-source",".png",context.cacheDir)
        val bitmap=Bitmap.createBitmap(300,300,Bitmap.Config.ARGB_8888);file.outputStream().use{bitmap.compress(Bitmap.CompressFormat.PNG,100,it)};bitmap.recycle()
        val output=object: java.io.OutputStream(){override fun write(value: Int){throw kotlinx.coroutines.CancellationException()}}
        try{assertTrue(runCatching{TiledPhotoExporter(context, ::nativeRegions).render(GalleryMedia("id",Uri.fromFile(file),"A.png","",0),PhotoRecipe(),PhotoExportOptions(PhotoFormat.PNG,8192),output)}.exceptionOrNull() is kotlinx.coroutines.CancellationException)
            assertTrue(context.cacheDir.listFiles()!!.none{it.name.startsWith("luma_tile_")})}finally{file.delete()}
    }


    @Test fun overlaysReachingPastTheEdgeAfterCroppingRenderClippedAndTiledExportMatchesPreview()=runBlocking{
        val context=RuntimeEnvironment.getApplication();val file=File.createTempFile("tile-source",".png",context.cacheDir)
        val bitmap=Bitmap.createBitmap(300,200,Bitmap.Config.ARGB_8888)
        for(y in 0 until bitmap.height)for(x in 0 until bitmap.width)bitmap.setPixel(x,y,Color.rgb((x*7+y*3)%256,(x*2+y*5)%256,if(x<150)40 else 220))
        file.outputStream().use{bitmap.compress(Bitmap.CompressFormat.PNG,100,it)}
        // Werte, wie sie nach starkem Hineinzoomen entstehen: Kennzeichen halb draußen, Linie und Abdeckung weit über den Rand, großer Text, breite Maske
        val recipe=PhotoRecipe(
            markups=listOf(PhotoMarkup("plate",MarkupKind.PIXELATE,listOf(MarkupPoint(-.15f,.1f),MarkupPoint(.2f,.5f)),blockSize=.3f),
                PhotoMarkup("line",MarkupKind.BRUSH,listOf(MarkupPoint(-3f,.75f),MarkupPoint(.5f,.75f)),width=.05f),
                PhotoMarkup("cover",MarkupKind.COVER,listOf(MarkupPoint(.9f,-.5f),MarkupPoint(1.5f,.1f))),
                PhotoMarkup("clone",MarkupKind.CLONE,listOf(MarkupPoint(.95f,.6f),MarkupPoint(1.4f,.62f)),width=.4f,sample=MarkupPoint(.6f,.5f))),
            texts=listOf(PhotoText("edge","Rand",x=1.2f,y=1.3f,size=.25f)),
            masks=listOf(PhotoMask("wide",x=-.2f,y=.5f,width=1.25f,height=3f,exposure=.5f)))
        val expected=PhotoEngine.render(bitmap,recipe);val output=ByteArrayOutputStream()
        try{
            // Raster beginnt am sichtbaren Rand: ganzer Block links oben einfarbig
            val block=expected.getPixel(0,20);for(y in 20 until 80)for(x in 0 until 60)assertEquals("$x,$y",block,expected.getPixel(x,y))
            assertNotEquals(block,expected.getPixel(0,19))
            assertEquals(0xFFFF5252.toInt(),expected.getPixel(299,0))
            TiledPhotoExporter(context, ::nativeRegions, block=128).render(GalleryMedia("source",Uri.fromFile(file),"Test.png","",0),recipe,PhotoExportOptions(PhotoFormat.PNG,8192),output)
            val actual=BitmapFactory.decodeByteArray(output.toByteArray(),0,output.size())
            try{for(y in 0 until 200)for(x in 0 until 300){val a=actual.getPixel(x,y);val e=expected.getPixel(x,y)
                assertTrue("$x,$y: ${Integer.toHexString(a)} / ${Integer.toHexString(e)}",abs(Color.red(a)-Color.red(e))<=3 && abs(Color.green(a)-Color.green(e))<=3 && abs(Color.blue(a)-Color.blue(e))<=3)}
            }finally{actual.recycle()}
            assertEquals(recipe,RecipeJson.readPhoto(RecipeJson.photo(recipe)))
        }finally{file.delete();expected.recycle();bitmap.recycle()}
    }
    @Test fun cloneAndHealWithSampleOutsideAfterCroppingReadFromTheNearestEdgeInPreviewAndTiledExport()=runBlocking{
        val context=RuntimeEnvironment.getApplication();val file=File.createTempFile("tile-source",".png",context.cacheDir)
        val bitmap=Bitmap.createBitmap(300,200,Bitmap.Config.ARGB_8888)
        for(y in 0 until bitmap.height)for(x in 0 until bitmap.width)bitmap.setPixel(x,y,Color.rgb((x*7+y*3)%256,(x*2+y*5)%256,if(x<150)40 else 220))
        file.outputStream().use{bitmap.compress(Bitmap.CompressFormat.PNG,100,it)}
        fun recipe(clone: MarkupPoint, heal: MarkupPoint)=PhotoRecipe(markups=listOf(
            PhotoMarkup("clone",MarkupKind.CLONE,listOf(MarkupPoint(.3f,.3f),MarkupPoint(.4f,.35f)),width=.08f,sample=clone),
            PhotoMarkup("heal",MarkupKind.HEAL,listOf(MarkupPoint(.6f,.7f),MarkupPoint(.7f,.72f)),width=.08f,sample=heal)))
        // Nach dem Zuschnitt außerhalb gespeichert; gelesen wird am nächsten Bildrand
        val outside=recipe(MarkupPoint(1.4f,.5f),MarkupPoint(-.3f,-2f));val edge=recipe(MarkupPoint(1f,.5f),MarkupPoint(0f,0f))
        val expected=PhotoEngine.render(bitmap,edge);val actual=PhotoEngine.render(bitmap,outside);val output=ByteArrayOutputStream()
        try{
            for(y in 0 until 200)for(x in 0 until 300)assertEquals("$x,$y",expected.getPixel(x,y),actual.getPixel(x,y))
            // Kein grauer Fleck: geheilte Stelle bleibt nahe am Original
            val healed=actual.getPixel(195,141);val original=bitmap.getPixel(195,141)
            assertTrue(abs(Color.red(healed)-Color.red(original))+abs(Color.green(healed)-Color.green(original))+abs(Color.blue(healed)-Color.blue(original))<300)
            TiledPhotoExporter(context, ::nativeRegions).render(GalleryMedia("source",Uri.fromFile(file),"Test.png","",0),outside,PhotoExportOptions(PhotoFormat.PNG,8192),output)
            val tiled=BitmapFactory.decodeByteArray(output.toByteArray(),0,output.size())
            try{for(y in 0 until 200)for(x in 0 until 300){val a=tiled.getPixel(x,y);val e=actual.getPixel(x,y)
                assertTrue("$x,$y: ${Integer.toHexString(a)} / ${Integer.toHexString(e)}",abs(Color.red(a)-Color.red(e))<=3 && abs(Color.green(a)-Color.green(e))<=3 && abs(Color.blue(a)-Color.blue(e))<=3)}
            }finally{tiled.recycle()}
        }finally{file.delete();expected.recycle();actual.recycle();bitmap.recycle()}
    }
    // Große Fotos: jeder Dekodier-Schritt liest das Bild ab dem Anfang, also wenige große Blöcke statt hunderter Kacheln
    @Test fun largeExportsDecodeInFewBlocks():Unit=kotlinx.coroutines.runBlocking {
        val context=RuntimeEnvironment.getApplication()
        val large=Bitmap.createBitmap(2700,1800,Bitmap.Config.ARGB_8888).apply {eraseColor(Color.GRAY)}
        val file=File.createTempFile("tile-count",".png",context.cacheDir);file.outputStream().use {large.compress(Bitmap.CompressFormat.PNG,100,it)};large.recycle()
        var decodes=0
        val counting={f:File->nativeRegions(f).let {inner->object:PhotoRegions {override val width=inner.width;override val height=inner.height
            override fun decode(bounds:Rect,sample:Int):Bitmap? {decodes++;return inner.decode(bounds,sample)};override fun close()=inner.close()}}}
        try {TiledPhotoExporter(context,counting).render(GalleryMedia("source",Uri.fromFile(file),"Large.png","",0),PhotoRecipe(exposure=.1f),PhotoExportOptions(PhotoFormat.PNG,8192),ByteArrayOutputStream())
            assertTrue("$decodes",decodes<=6)
        } finally {file.delete()}
    }
    // Perspektive dehnt die Quellregion: Blöcke nur so weit verkleinern, wie die Speichergrenze verlangt; mit genug Speicher bleiben sie groß
    @Test fun perspectiveExportsKeepEachDecodedRegionSmall():Unit=kotlinx.coroutines.runBlocking {
        val context=RuntimeEnvironment.getApplication()
        val large=Bitmap.createBitmap(2700,1800,Bitmap.Config.ARGB_8888).apply {eraseColor(Color.GRAY)}
        val file=File.createTempFile("tile-perspective",".png",context.cacheDir);file.outputStream().use {large.compress(Bitmap.CompressFormat.PNG,100,it)};large.recycle()
        var largest=0;var decodes=0
        val measuring={f:File->nativeRegions(f).let {inner->object:PhotoRegions {override val width=inner.width;override val height=inner.height
            override fun decode(bounds:Rect,sample:Int):Bitmap? {decodes++;largest=maxOf(largest,bounds.width()*bounds.height()/(sample*sample));return inner.decode(bounds,sample)};override fun close()=inner.close()}}}
        suspend fun export(memory:Long) {largest=0;decodes=0
            TiledPhotoExporter(context,measuring,memory=memory).render(GalleryMedia("source",Uri.fromFile(file),"Large.png","",0),PhotoRecipe(perspectiveY=.3f),PhotoExportOptions(PhotoFormat.PNG,8192),ByteArrayOutputStream())}
        try {
            export(4_000_000)
            assertTrue("$largest",largest*4L<4_000_000)
            export(Long.MAX_VALUE)
            assertTrue("$decodes",decodes<=6)
        } finally {file.delete()}
    }
    private fun nativeRegions(file: File): PhotoRegions {
        val source=BitmapFactory.decodeFile(file.path)
        return object: PhotoRegions {
            override val width=source.width;override val height=source.height
            override fun decode(bounds: Rect,sample: Int): Bitmap {
                val crop=Bitmap.createBitmap(source,bounds.left,bounds.top,bounds.width(),bounds.height())
                if(sample==1)return crop
                return Bitmap.createScaledBitmap(crop,(bounds.width()+sample-1)/sample,(bounds.height()+sample-1)/sample,true).also{if(it!==crop)crop.recycle()}
            }
            override fun close(){source.recycle()}
        }
    }
    private fun abs(value: Int)=kotlin.math.abs(value)
}
