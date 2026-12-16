package de.luma.gallery.data

import org.junit.Assert.assertTrue
import org.junit.Test

class SharpnessTest {
    @Test fun edgesScoreHigherThanSmoothGradients() {
        val size=64
        val checker=IntArray(size*size) {i->if((i%size/4+i/size/4)%2==0) 0xFFFFFFFF.toInt() else 0xFF000000.toInt()}
        val gradient=IntArray(size*size) {i->val v=(i%size)*4;(0xFF shl 24) or (v shl 16) or (v shl 8) or v}
        val sharp=Sharpness.score(checker,size,size);val soft=Sharpness.score(gradient,size,size)
        assertTrue("$sharp > $soft",sharp>Sharpness.BLURRY && soft<Sharpness.BLURRY)
    }
}
