package com.sidezbros.double_hotbar.mixin;

import net.minecraft.text.Text;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * {@code SubtitlesHud.SubtitleEntry} is package-private, so a normal shadow is
 * not possible from this package. This interface mixin adds a public accessor
 * for {@code getText()} to it, which lets {@link SubtitlesHudMixin} measure the
 * width of the visible subtitle lines.
 */
@Mixin(targets = "net.minecraft.client.gui.hud.SubtitlesHud$SubtitleEntry")
public interface SubtitleEntryAccessor {

    @Invoker("getText")
    Text quad$getText();

    @Invoker("canHearFrom")
    boolean quad$canHearFrom(Vec3d pos);

    @Invoker("removeExpired")
    void quad$removeExpired(double expiry);

    @Invoker("hasSounds")
    boolean quad$hasSounds();
}