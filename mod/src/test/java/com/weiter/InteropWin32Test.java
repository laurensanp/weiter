package com.weiter;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class InteropWin32Test {

    @Test
    void win32ImplementationExists() throws ClassNotFoundException {
        Class<?> clazz = Class.forName("com.weiter.InteropWin32");
        assertTrue(InteropImpl.class.isAssignableFrom(clazz));
    }
}
