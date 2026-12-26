// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.provider.youtube

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.ObjectInputStream
import java.io.ObjectOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.mozilla.javascript.Context
import org.mozilla.javascript.ContextFactory
import org.mozilla.javascript.NativeObject
import org.schabi.newpipe.extractor.utils.JavaScript

/** The JavaScript engine NewPipe Extractor brings along. */
class RhinoTest {
    /** Engine objects packed as Java objects were a way to run code; the engine must not unpack them. */
    @Test
    fun itsObjectsAreNotBuiltFromOutsideData() {
        val packed = ByteArrayOutputStream()
        // 23 is Context.FEATURE_JAVA_SERIALIZATION: only for packing the sample. Versions that do not know it always allow it.
        val sampler = object : ContextFactory() {
            override fun hasFeature(cx: Context, featureIndex: Int) = featureIndex == 23 || super.hasFeature(cx, featureIndex)
        }
        sampler.call { ObjectOutputStream(packed).use { it.writeObject(NativeObject()) } }
        assertThrows(IOException::class.java) { ObjectInputStream(packed.toByteArray().inputStream()).readObject() }
    }

    /** The calls NewPipe Extractor makes for a song's address, with the kind of code a player page has. */
    @Test
    fun playerScriptsStillRun() {
        val script = """
            var Yx={kQ:function(a,b){a.splice(0,b)},d3:function(a){a.reverse()},Ga:function(a,b){var c=a[0];a[0]=a[b%a.length];a[b%a.length]=c}};
            var turn=function(a){a=a.split("");Yx.Ga(a,3);Yx.kQ(a,1);Yx.d3(a,7);
            try{a.push(String.fromCharCode(48+[1,2,3].reduce((x,y)=>x+y)));new Date(0).getTime()||a.push("z")}catch(d){return "bad"}
            return a.join("").replace(/[z]+${'$'}/,function(m){return m.length})};
        """.trimIndent()
        JavaScript.compileOrThrow(script)
        assertEquals("feacb61", JavaScript.run(script, "turn", "abcdef"))
        assertThrows(Exception::class.java) { JavaScript.compileOrThrow("function(") }
    }
}
