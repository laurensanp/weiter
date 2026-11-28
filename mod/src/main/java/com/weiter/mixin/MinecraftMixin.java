package com.weiter.mixin;

import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;

/**
 * Empty: applied after Voxy's Minecraft mixin (higher priority) so that
 * {@link com.weiter.WeiterMixinPlugin#postApply} sees Voxy's merged device check.
 */
@Mixin(value = Minecraft.class, priority = 2000)
public class MinecraftMixin {
}
