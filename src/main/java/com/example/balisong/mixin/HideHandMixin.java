package com.example.balisong.mixin;

import com.example.balisong.BalisongClient;
import net.minecraft.client.renderer.ItemInHandRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemInHandRenderer.class)
public class HideHandMixin {
    // require = 0: if the method name differs, the game still starts
    @Inject(method = "submitHandsWithItems", at = @At("HEAD"), cancellable = true, require = 0)
    private void balisong$hideHand(CallbackInfo ci) {
        if (BalisongClient.isPlaying()) ci.cancel();
    }
}
