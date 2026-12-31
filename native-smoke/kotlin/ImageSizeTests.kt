// ImageSize.aspectWrap(): as large as the space allows at the sprite's aspect ratio, in a Box, a Column and a Row.
// ImageSize.native() stays the sprite's own size. Uses the wolf hull sprite, 52 x 96.

import com.fs.starfarer.api.Global
import org.starficz.starui.*
import org.starficz.starui.Alignment
import org.starficz.starui.components.Box
import org.starficz.starui.components.Column
import org.starficz.starui.components.Image
import org.starficz.starui.components.Row
import org.starficz.starui.modifier.align
import org.starficz.starui.modifier.anchor
import org.starficz.starui.modifier.Modifier
import org.starficz.starui.modifier.padding
import org.starficz.starui.vanilla.BoxedUIImage
import java.awt.Color

private const val WOLF = "graphics/ships/wolf/wolf_base.png"
private fun imageAt(x: Float, y: Float) = Modifier.anchor(Anchor.inside.topLeft.ofParent(x, y))

fun registerImageSizeTests() {
    StarUITestSuite.group("image-aspect-wrap") {
        if (Global.getSettings().getSprite(WOLF).width == 0f) runCatching { Global.getSettings().loadTexture(WOLF) }
        val sprite = Global.getSettings().getSprite(WOLF)
        expect(sprite.width == 52f && sprite.height == 96f, "the wolf sprite is loaded at 52 x 96 (${sprite.width} x ${sprite.height})")

        lateinit var inBox: BoxedUIImage
        lateinit var inPaddedBox: BoxedUIImage
        lateinit var inColumn: BoxedUIImage
        lateinit var inRow: BoxedUIImage
        lateinit var native: BoxedUIImage
        root.Box(Size.exact(90f, 60f), imageAt(40f, 40f)) {
            inBox = Image(WOLF, ImageSize.aspectWrap(), Modifier.align(Alignment.Center))
        }
        root.Box(Size.exact(90f, 60f), imageAt(160f, 40f).padding(10f)) {
            inPaddedBox = Image(WOLF, ImageSize.aspectWrap())
        }
        root.Column(Size.mixed(Axis.Exact(200f), Axis.WrapContent), imageAt(280f, 40f)) {
            inColumn = Image(WOLF, ImageSize.aspectWrap())
        }
        root.Row(Size.mixed(Axis.WrapContent, Axis.Exact(48f)), imageAt(500f, 40f)) {
            inRow = Image(WOLF, ImageSize.aspectWrap())
        }
        root.Box(Size.exact(200f, 200f), imageAt(560f, 40f)) {
            native = Image(WOLF, ImageSize.native())
        }
        frame()

        near(inBox.h, 60f, "in a 90 x 60 Box a tall sprite takes the full height")
        near(inBox.w, 60f * 52f / 96f, "at its own aspect ratio")
        near(inPaddedBox.h, 40f, "a Box's padding is taken off the room")
        near(inPaddedBox.w, 40f * 52f / 96f, "at the same ratio")
        near(inColumn.w, 200f, "in a Column 200 wide it takes the width", tolerance = 1f)
        near(inColumn.h, 200f * 96f / 52f, "and the height follows", tolerance = 1f)
        near(inRow.h, 48f, "in a Row 48 tall it takes the height")
        near(inRow.w, 48f * 52f / 96f, "and the width follows")
        near(native.w, 52f, "ImageSize.native() stays the sprite's own width in a larger Box")
        near(native.h, 96f, "and height")
        screenshot("final")
    }

    StarUITestSuite.group("image-tint-and-angle") {
        val checkPath = Global.getSettings().getSpriteName("ui", "checkmark")
        val sortPath = Global.getSettings().getSpriteName("ui", "sortIcon")
        val styled = UIState(true)
        lateinit var tinted: BoxedUIImage
        lateinit var sort0: BoxedUIImage
        lateinit var sort180: BoxedUIImage
        lateinit var reused: BoxedUIImage
        root.Row(Size.wrapContent(), imageAt(40f, 40f), spacing = 16f) {
            tinted = Image(checkPath, Size.exact(32f, 32f), color = Color(220, 40, 40))
            sort0 = Image(sortPath, Size.exact(32f, 32f), color = Color.WHITE, angle = 0f)
            sort180 = Image(sortPath, Size.exact(32f, 32f), color = Color.WHITE, angle = 180f)
            reused = Image(
                checkPath,
                Size.exact(32f, 32f),
                color = if (styled.value) Color(40, 220, 40) else null,
                angle = if (styled.value) 180f else 0f
            )
        }
        frame()
        val firstReused = reused
        expect(tinted.color == Color(220, 40, 40), "Image applies color tint to BoxedUIImage")
        val redFrac = fraction(tinted.position.x, tinted.position.y, tinted.w, tinted.h) { it.r > 140 && it.g < 80 && it.b < 80 }
        expect(redFrac > 0.05f, "red-tinted white checkmark renders red pixels (fraction $redFrac)")

        expect(sort0.angle == 0f && sort180.angle == 180f, "Image applies angle to BoxedUIImage")
        val lit = { c: Rgb -> c.r > 140 && c.g > 140 && c.b > 140 }
        val top0 = fraction(sort0.position.x, sort0.position.y + 16f, 32f, 16f, lit)
        val bot0 = fraction(sort0.position.x, sort0.position.y, 32f, 16f, lit)
        val top180 = fraction(sort180.position.x, sort180.position.y + 16f, 32f, 16f, lit)
        val bot180 = fraction(sort180.position.x, sort180.position.y, 32f, 16f, lit)
        expect((top0 > bot0 && bot180 > top180) || (bot0 > top0 && top180 > bot180),
            "180-degree rotation flips asymmetric sortIcon pixels (0deg top=$top0 bot=$bot0; 180deg top=$top180 bot=$bot180)")

        val greenBefore = fraction(reused.position.x, reused.position.y, reused.w, reused.h) { it.g > 140 && it.r < 80 }
        expect(greenBefore > 0.05f, "reused image starts tinted green (fraction $greenBefore)")

        styled.value = false
        frame()
        expect(reused === firstReused, "changing color/angle reuses the same BoxedUIImage")
        expect(reused.color == Color.WHITE && reused.angle == 0f, "null color and 0f angle reset to Color.WHITE and 0f")
        val whiteAfter = fraction(reused.position.x, reused.position.y, reused.w, reused.h, lit)
        expect(whiteAfter > 0.05f, "reset image renders untinted white pixels (fraction $whiteAfter)")
        screenshot("final")
    }
}
