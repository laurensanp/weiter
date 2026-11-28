package com.weiter.mixin;

import me.cortex.voxy.client.iris.IrisVoxyRenderPipelineData;
import org.spongepowered.asm.mixin.Mixin;

/**
 * Empty: lets {@link com.weiter.WeiterMixinPlugin#postApply} take the Iris-only builder methods
 * out of Voxy's pack pipeline data class when it loads.
 */
@Mixin(value = IrisVoxyRenderPipelineData.class, remap = false)
public class IrisVoxyRenderPipelineDataMixin {
}
