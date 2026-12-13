package com.flipperx.assist;

import com.flipperx.assist.port.Ports;

import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.List;
import java.util.Set;

public class MixinPlugin implements IMixinConfigPlugin {
    protected List<String> legacy() {
        return List.of(
                "legacy.ContainerRenderMixin",
                "legacy.OrderMarkMixin",
                "legacy.OrdersTotalMixin",
                "legacy.SlotClickMixin",
                "legacy.RecipeBookScreenMixin",
                "legacy.ChatComponentMixin",
                "legacy.ChatScreenRenderMixin",
                "legacy.CommandSuggestionsRenderMixin",
                "legacy.SignEditScreenRenderMixin",
                "legacy.SignFieldAccessor",
                "legacy.HoveredSlotAccessor",
                "legacy.CoveredSignMixin");
    }

    protected List<String> v264() {
        return List.of(
                "v264.ContainerRenderMixin",
                "v264.SlotMarkMixin",
                "v264.SlotTooltipMixin",
                "v264.OrdersTotalMixin",
                "v264.SlotClickMixin",
                "v264.RecipeBookScreenMixin",
                "v264.ChatComponentMixin",
                "v264.ChatScreenRenderMixin",
                "v264.CommandSuggestionsRenderMixin",
                "v264.SignEditScreenRenderMixin",
                "v264.HoveredSlotInvoker",
                "v264.CoveredSignMixin");
    }

    @Override
    public void onLoad(String mixinPackage) {
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        return true;
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
    }

    @Override
    public List<String> getMixins() {
        return Ports.V264 ? v264() : legacy();
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }
}
