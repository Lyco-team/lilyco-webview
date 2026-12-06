package org.lilyco.webview

import org.junit.Assert.*
import org.junit.Test

class GamePackageTest {
    @Test fun kirikiri() {
        val layout=GamePackage.detect(listOf("assets/file/data.xp3","lib/arm64-v8a/libgame.so"))
        assertEquals(GameEngine.KIRIKIRI,layout.engine)
        assertEquals("data.xp3",GamePackage.target(layout,"assets/file/data.xp3"))
        assertNull(GamePackage.target(layout,"lib/arm64-v8a/libgame.so"))
    }
    @Test fun ons() {
        val layout=GamePackage.detect(listOf("assets/arc.nsa","assets/arc1.nsa","assets/nscript.dat","assets/mpg/op.mp4"))
        assertEquals(GameEngine.ONS,layout.engine)
        assertEquals("nscript.dat",GamePackage.target(layout,"assets/nscript.dat"))
        assertEquals("mpg/op.mp4",GamePackage.target(layout,"assets/mpg/op.mp4"))
        assertFalse(layout.engine.playable)
    }
    @Test fun renpyAndroid() {
        val layout=GamePackage.detect(listOf("assets/x-game/x-script/x-intro.rpyc","assets/x-game/x-images/x-test.png","assets/x-renpy/x-main.py"))
        assertEquals(GameEngine.RENPY,layout.engine)
        assertEquals("script/intro.rpyc",GamePackage.target(layout,"assets/x-game/x-script/x-intro.rpyc"))
        assertNull(GamePackage.target(layout,"assets/x-renpy/x-main.py"))
        assertNull(GamePackage.target(layout,"assets/x-game/x-lib.so"))
        assertFalse(layout.engine.playable)
    }
    @Test fun rpgMaker() {
        for((core,engine) in listOf("rpg_core.js" to GameEngine.RPG_MV,"rmmz_core.js" to GameEngine.RPG_MZ)) {
            val layout=GamePackage.detect(listOf("assets/www/index.html","assets/www/js/$core","assets/www/data/System.json"))
            assertEquals(engine,layout.engine)
            assertTrue(engine.web)
            assertEquals("data/System.json",GamePackage.target(layout,"assets/www/data/System.json"))
        }
    }
    @Test fun unsafePaths() {
        for(path in listOf("../secret","/abs","a/../b","a//b","a\\b","C:/x")) assertFalse(path,GamePackage.safePath(path))
        assertThrows(IllegalArgumentException::class.java) {
            GamePackage.target(GamePackage.Layout(GameEngine.RENPY,"game/",true),"game/x-../secret")
        }
    }
    @Test fun unrelatedAndAmbiguous() {
        assertThrows(IllegalArgumentException::class.java) { GamePackage.detect(listOf("classes.dex","assets/index.html")) }
        assertThrows(IllegalArgumentException::class.java) {
            GamePackage.detect(listOf("data.xp3","assets/arc.nsa","assets/nscript.dat"))
        }
    }
}
