package org.lilyco.webview

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(AndroidJUnit4::class)
@android.annotation.TargetApi(29)
class GameImportSmokeTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val resolver = context.contentResolver

    private fun fixture(entries: Map<String, ByteArray>): Uri {
        val values=ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME,"lyco-test-${UUID.randomUUID()}.zip")
            put(MediaStore.Downloads.MIME_TYPE,"application/zip")
            put(MediaStore.Downloads.IS_PENDING,1)
        }
        val uri=requireNotNull(resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,values))
        try {
            ZipOutputStream(requireNotNull(resolver.openOutputStream(uri))).use { out ->
                entries.forEach { (path,bytes) ->
                    out.putNextEntry(ZipEntry(path))
                    out.write(bytes)
                    out.closeEntry()
                }
            }
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING,0)
            resolver.update(uri,values,null,null)
            return uri
        } catch(t:Throwable) { resolver.delete(uri,null,null); throw t }
    }
    private fun text(value:String)=value.toByteArray(Charsets.UTF_8)
    private fun withGame(entries:Map<String,ByteArray>,engine:GameEngine,action:(GameImporter.Game,File)->Unit) {
        val uri=fixture(entries)
        var game:GameImporter.Game?=null
        try {
            val imported=GameImporter.import(context,listOf(uri))
            game=imported
            assertEquals(engine,imported.engine)
            assertTrue(GameImporter.list(context).any { it.id==imported.id && it.engine==engine })
            val root=File(context.filesDir,"games/${imported.id}")
            action(imported,File(root,"data"))
            assertFalse(File(root,"source.zip").exists())
        } finally {
            resolver.delete(uri,null,null)
            game?.let { File(context.filesDir,"games/${it.id}").deleteRecursively() }
        }
    }

    @Test fun xp3Import() = withGame(mapOf(
        "assets/file/data.xp3" to byteArrayOf(88,80,51,13,10),
        "lib/arm64-v8a/libgame.so" to text("not executed")
    ),GameEngine.KIRIKIRI) { _,root ->
        assertTrue(File(root,"data.xp3").isFile)
        assertFalse(File(root,"libgame.so").exists())
    }

    @Test fun onsImport() = withGame(mapOf(
        "assets/arc.nsa" to text("synthetic archive marker"),
        "assets/nscript.dat" to text("synthetic script marker"),
        "assets/mpg/op.mp4" to text("synthetic media")
    ),GameEngine.ONS) { _,root ->
        assertTrue(File(root,"arc.nsa").isFile)
        assertTrue(File(root,"nscript.dat").isFile)
        assertTrue(File(root,"mpg/op.mp4").isFile)
    }

    @Test fun renpyImport() = withGame(mapOf(
        "assets/x-game/x-script/x-intro.rpyc" to text("synthetic script marker"),
        "assets/x-game/x-images/x-test.png" to text("synthetic asset"),
        "assets/x-game/x-native.so" to text("not executed")
    ),GameEngine.RENPY) { _,root ->
        assertTrue(File(root,"script/intro.rpyc").isFile)
        assertTrue(File(root,"images/test.png").isFile)
        assertFalse(File(root,"native.so").exists())
    }

    @Test fun rejectTraversalAndCollisions() {
        val before=GameImporter.list(context).map { it.id }.toSet()
        for(entries in listOf(
            mapOf("assets/file/data.xp3" to byteArrayOf(88,80,51,13),"../escape" to text("x")),
            mapOf("assets/file/data.xp3" to byteArrayOf(88,80,51,13),"other/DATA.xp3" to byteArrayOf(88,80,51,13))
        )) {
            val uri=fixture(entries)
            try {
                assertThrows(IllegalArgumentException::class.java) { GameImporter.import(context,listOf(uri)) }
            } finally { resolver.delete(uri,null,null) }
        }
        assertEquals(before,GameImporter.list(context).map { it.id }.toSet())
        assertFalse(File(context.filesDir,"games").listFiles().orEmpty().any { it.name.startsWith(".stage-") })
    }

    @Test fun rpgOfflineWebRuntime() {
        for((engine,core) in listOf(GameEngine.RPG_MV to "rpg_core.js",GameEngine.RPG_MZ to "rmmz_core.js")) {
            val html="""<!doctype html><html><head><meta name="viewport" content="width=device-width, initial-scale=1"></head>
                <body><h1 id="status">LOADING</h1><script src="js/$core"></script></body></html>"""
            val js="""fetch('data/System.json').then(r=>{if(!r.ok) throw Error(r.status);return r.json()})
                .then(d=>{localStorage.setItem('smoke',d.name);document.getElementById('status').textContent=localStorage.getItem('smoke')})
                .catch(()=>{document.getElementById('status').textContent='FAILED'});"""
            withGame(mapOf("assets/www/index.html" to text(html),
                "assets/www/js/$core" to text(js),
                "assets/www/data/System.json" to text("{\"name\":\"LYCO_OFFLINE_OK_${engine.name}\"}")
            ),engine) { game,_ ->
                val device=UiDevice.getInstance(instrumentation)
                val intent=Intent(context,WebGameActivity::class.java).putExtra("game",game.id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                try {
                    context.startActivity(intent)
                    assertTrue("Offline WebView did not render ${engine.name}",
                        device.wait(Until.hasObject(By.text("LYCO_OFFLINE_OK_${engine.name}")),20000))
                } finally {
                    device.pressBack()
                    device.waitForIdle()
                }
            }
        }
    }
}
