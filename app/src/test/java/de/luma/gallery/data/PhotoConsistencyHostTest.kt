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
class PhotoConsistencyHostTest {
    @Test fun hslBandsIgnoreNearGreyShadowsAndHighlightsButKeepSaturatedColors() {
        val hsl=FloatArray(3)
        for(grey in listOf(Color.rgb(20,18,18),Color.rgb(250,252,255),Color.rgb(128,128,128))) {androidx.core.graphics.ColorUtils.colorToHSL(grey,hsl);assertTrue(PhotoAdjustmentsRenderer.chromaWeight(hsl[1],hsl[2])<.15f)}
        androidx.core.graphics.ColorUtils.colorToHSL(Color.rgb(200,40,40),hsl);assertEquals(1f,PhotoAdjustmentsRenderer.chromaWeight(hsl[1],hsl[2]),0f)
        val source=Bitmap.createBitmap(2,1,Bitmap.Config.ARGB_8888).apply {setPixel(0,0,Color.rgb(20,18,18));setPixel(1,0,Color.rgb(200,40,40))}
        val red=PhotoHsl(PhotoHsl().bands.mapIndexed {i,band->if(i==0) band.copy(saturation=1f,lightness=1f) else band})
        val result=PhotoEngine.render(source,PhotoRecipe(hsl=red))
        try {val dark=result.getPixel(0,0);assertTrue("$dark",Color.red(dark)<40 && Color.red(dark)-Color.green(dark)<8);assertNotEquals(Color.rgb(200,40,40),result.getPixel(1,0))} finally {source.recycle();result.recycle()}
    }
    @Test fun sharpeningRadiusFollowsTheSourceResolution() {
        assertEquals(1,PhotoEngine.sharpenStep(800/1280f));assertEquals(1,PhotoEngine.sharpenStep(1f));assertEquals(3,PhotoEngine.sharpenStep(4096/1280f));assertEquals(13,PhotoEngine.sharpenStep(16384/1280f))
        val large=Bitmap.createBitmap(2600,6,Bitmap.Config.ARGB_8888)
        for(y in 0 until 6) for(x in 0 until 2600) large.setPixel(x,y,if(x<1300) Color.rgb(100,100,100) else Color.rgb(200,200,200))
        val small=Bitmap.createBitmap(large,1200,0,200,6)
        val wide=PhotoEngine.render(large,PhotoRecipe(sharpness=1f));val narrow=PhotoEngine.render(small,PhotoRecipe(sharpness=1f))
        try {
            assertTrue(Color.red(wide.getPixel(1301,3))>200);assertTrue(Color.red(wide.getPixel(1298,3))<100)
            assertEquals(200,Color.red(narrow.getPixel(102,3)));assertTrue(Color.red(narrow.getPixel(100,3))>200)
        } finally {large.recycle();small.recycle();wide.recycle();narrow.recycle()}
    }
    @Test fun cloneAndHealLookTheSameInPreviewAndTiledExport()=runBlocking {
        val context=RuntimeEnvironment.getApplication();val file=File.createTempFile("retouch-source",".png",context.cacheDir)
        val bitmap=Bitmap.createBitmap(300,200,Bitmap.Config.ARGB_8888)
        for(y in 0 until 200) for(x in 0 until 300) bitmap.setPixel(x,y,Color.rgb((x*7+y*3)%256,(x*2+y*5)%256,if(x<150) 40 else 220))
        file.outputStream().use {bitmap.compress(Bitmap.CompressFormat.PNG,100,it)}
        val recipe=PhotoRecipe(markups=listOf(PhotoMarkup("clone",MarkupKind.CLONE,listOf(MarkupPoint(.6f,.3f),MarkupPoint(.8f,.4f)),width=.08f,sample=MarkupPoint(.2f,.3f)),
            PhotoMarkup("heal",MarkupKind.HEAL,listOf(MarkupPoint(.6f,.7f),MarkupPoint(.75f,.75f)),width=.1f,opacity=.8f,sample=MarkupPoint(.2f,.7f))))
        val expected=PhotoEngine.render(bitmap,recipe);val output=ByteArrayOutputStream()
        try {
            TiledPhotoExporter(context,::nativeRegions,block=128).render(GalleryMedia("source",Uri.fromFile(file),"Test.png","",0),recipe,PhotoExportOptions(PhotoFormat.PNG,8192),output)
            val actual=BitmapFactory.decodeByteArray(output.toByteArray(),0,output.size())
            try {
                var changed=0
                for(y in 40 until 170) for(x in 160 until 260) {val a=actual.getPixel(x,y);val e=expected.getPixel(x,y);if(e!=bitmap.getPixel(x,y)) changed++
                    assertTrue("$x,$y: ${Integer.toHexString(a)} / ${Integer.toHexString(e)}",kotlin.math.abs(Color.red(a)-Color.red(e))<=2 && kotlin.math.abs(Color.green(a)-Color.green(e))<=2 && kotlin.math.abs(Color.blue(a)-Color.blue(e))<=2)}
                assertTrue(changed>500)
            } finally {actual.recycle()}
        } finally {file.delete();expected.recycle();bitmap.recycle()}
    }
    @Test fun collageTilesDecodeSharpEnoughForTheirCellAndZoom() {
        assertEquals(2048,CollageEngine.tileEdge(4000,3000,CollageTile(),RectF(0f,0f,2048f,1536f)))
        assertEquals(4096,CollageEngine.tileEdge(4000,3000,CollageTile(),RectF(0f,0f,2460f,4096f)))
        assertEquals(2000,CollageEngine.tileEdge(4000,3000,CollageTile(zoom=2f),RectF(0f,0f,1000f,500f)))
        assertEquals(1334,CollageEngine.tileEdge(4000,3000,CollageTile(quarterTurns=1),RectF(0f,0f,1000f,500f)))
        assertEquals(2304,CollageEngine.tileEdge(4000,3000,CollageTile(),RectF(0f,0f,2460f,4096f),budget=100_000_000L))
        assertEquals(2048,CollageEngine.tileEdge(4000,3000,CollageTile(),RectF(0f,0f,2460f,4096f),budget=50_000_000L))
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
}
