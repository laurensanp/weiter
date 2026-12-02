package com.weiter.mixin;

import com.weiter.GlContext;
import com.weiter.Weiter;
import me.cortex.voxy.client.VoxyClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** On Vulkan without WEITER's OpenGL context Voxy's start would crash: skipped, Voxy then counts as unavailable. */
@Mixin(value = VoxyClient.class, remap = false)
public class VoxyClientMixin {

    @Inject(method = "initVoxyClient", at = @At("HEAD"), cancellable = true)
    private static void weiter$needsGlContext(CallbackInfo ci) {
        if (Weiter.isVulkan() && !GlContext.ready()) {
            ci.cancel();
        }
    }
}
