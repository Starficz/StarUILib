package org.starficz.starui.internal

import com.thoughtworks.xstream.XStream
import com.thoughtworks.xstream.converters.Converter
import com.thoughtworks.xstream.converters.MarshallingContext
import com.thoughtworks.xstream.converters.UnmarshallingContext
import com.thoughtworks.xstream.io.HierarchicalStreamReader
import com.thoughtworks.xstream.io.HierarchicalStreamWriter
import com.thoughtworks.xstream.mapper.Mapper
import org.starficz.starui.UIState
import org.starficz.starui.runtime.VanillaStoreEntry

/**
 * Keeps StarUI's runtime objects out of campaign saves when a vanilla or mod bug leaks a live UI tree into XStream's
 * save graph (for example, a rule command holding an InteractionDialogAPI or TextPanelAPI).
 *
 * Every matched class is replaced via XStream's `resolves-to` with `null` (or a plain `java.lang.Object` for
 * [VanillaStoreEntry] items stored in vanilla's `ObjectRepository`, whose `readResolve()` rejects `null`), with no
 * fields marshalled and no `id`/`reference` tracking (`addImmutableType(..., false)`). Because XStream reads
 * `resolves-to` before `class` / tag names on load, a save written while StarUILib is enabled still loads cleanly even
 * if StarUILib is later updated or removed.
 *
 * [UIState] is excluded so a mod that keeps one on a saved campaign object keeps its value; its subscriber and
 * observer lists are `@Transient` so it never pulls UI objects into the save.
 */
internal fun configureStarUIXStream(x: XStream) {
    x.registerConverter(StarUITransientConverter(x), XStream.PRIORITY_VERY_HIGH)
}

private class StarUITransientConverter(private val x: XStream) : Converter {
    private val mapper: Mapper = x.mapper

    override fun canConvert(type: Class<*>?): Boolean {
        if (type == null || type.isArray || type == UIState::class.java) return false
        val name = type.name
        if (!name.startsWith("org.starficz.starui.") && !name.startsWith("org.starficz.staruisamples.")) return false
        // Skip id/reference tracking on marshal so multiple references to the same transient object never emit a
        // `reference` attribute that could fail to resolve against a `resolves-to="null"` element on load.
        x.addImmutableType(type, false)
        return true
    }

    override fun marshal(source: Any, writer: HierarchicalStreamWriter, context: MarshallingContext) {
        // Vanilla's ObjectRepository.readResolve() classifies every saved element and throws NPE on null; every other
        // slot (fields of any reference type, lists, maps) accepts null cleanly without type-assignability failures.
        val replacement: Class<*> = if (source is VanillaStoreEntry) Any::class.java else Mapper.Null::class.java
        val resolvesTo = mapper.aliasForSystemAttribute("resolves-to")
        if (resolvesTo != null) {
            writer.addAttribute(resolvesTo, mapper.serializedClass(replacement))
        }
    }

    override fun unmarshal(reader: HierarchicalStreamReader, context: UnmarshallingContext): Any? = null
}
