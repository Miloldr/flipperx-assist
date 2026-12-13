package com.flipperx.assist.mixin.legacy;

import net.minecraft.client.gui.font.TextFieldHelper;
import net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(AbstractSignEditScreen.class)
public interface SignFieldAccessor {
    @Accessor("line")
    int bzassist$getLine();

    @Accessor("signField")
    TextFieldHelper bzassist$getSignField();
}
