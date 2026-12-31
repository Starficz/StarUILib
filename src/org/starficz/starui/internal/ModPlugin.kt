package org.starficz.starui.internal

import com.fs.starfarer.api.BaseModPlugin
import com.fs.starfarer.api.Global
import com.thoughtworks.xstream.XStream
import org.starficz.starui.StarUIManager


internal class ModPlugin : BaseModPlugin() {
    override fun configureXStream(x: XStream) = configureStarUIXStream(x)

    // the core tabs' panels come through the API's tab listener; the other screens through hooks (patches/)
    override fun onGameLoad(newGame: Boolean) = StarUIManager.initAtGameLoad()

    override fun onApplicationLoad() {
        StarUIManager.initAtApplicationLoad()
        // The showcase: in devMode, Ctrl + Shift + U opens it on the title screen, in the campaign and in combat
        if (Global.getSettings().isDevMode) {
            StarUIManager.registerPlugin(org.starficz.staruisamples.showcase.Showcase.Plugin())
        }
        // Older title-screen demo panel, for manual testing only:
        // StarUIManager.registerPlugin(org.starficz.staruisamples.ExampleUIPlugin.ExampleStarUIPlugin())
    }
}