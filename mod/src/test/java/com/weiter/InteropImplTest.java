package com.weiter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.renderpearl.backend.vulkan.VulkanDevice;
import java.lang.reflect.Method;
import org.junit.jupiter.api.Test;

class InteropImplTest {

    @Test
    void interfaceDeclaresSupported() throws NoSuchMethodException {
        assertTrue(InteropImpl.class.isInterface());
        Method supported = InteropImpl.class.getMethod("supported", VulkanDevice.class);
        assertEquals(boolean.class, supported.getReturnType());
    }
}
