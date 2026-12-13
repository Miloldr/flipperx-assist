package com.flipperx.assist.port;

public final class Ports {
    private Ports() {}

    public static final boolean V264 = Ports.class.getClassLoader()
            .getResource("net/minecraft/client/gui/components/inventory/SlotWidget.class") != null;
}
