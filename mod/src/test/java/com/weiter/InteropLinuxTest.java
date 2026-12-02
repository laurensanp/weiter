package com.weiter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;
import org.junit.jupiter.api.Test;

class InteropLinuxTest {

    @Test
    void linuxImplementationExists() throws ClassNotFoundException {
        Class<?> clazz = Class.forName("com.weiter.InteropLinux");
        assertTrue(InteropImpl.class.isAssignableFrom(clazz));
    }

    @Test
    void linuxRequestsTheFdExtensions() {
        assertEquals(Set.of("VK_KHR_external_memory_fd", "VK_KHR_external_semaphore_fd"),
            new InteropLinux().deviceExtensions());
    }

    @Test
    void win32RequestsTheWin32Extensions() {
        assertEquals(Set.of("VK_KHR_external_memory_win32", "VK_KHR_external_semaphore_win32"),
            new InteropWin32().deviceExtensions());
    }
}
