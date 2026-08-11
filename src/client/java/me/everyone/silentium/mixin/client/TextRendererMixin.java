package me.everyone.silentium.mixin.client;

import me.everyone.silentium.client.api.nameprotect.NameProtectUtil;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.text.OrderedText;
import net.minecraft.text.StringVisitable;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(TextRenderer.class)
public abstract class TextRendererMixin {
    @ModifyVariable(method = "draw(Ljava/lang/String;FFIZLorg/joml/Matrix4f;Lnet/minecraft/client/render/VertexConsumerProvider;Lnet/minecraft/client/font/TextRenderer$TextLayerType;II)I", at = @At("HEAD"), argsOnly = true)
    private String silentium$protectStringDraw(String text) {
        return NameProtectUtil.protectString(text);
    }

    @ModifyVariable(method = "draw(Lnet/minecraft/text/Text;FFIZLorg/joml/Matrix4f;Lnet/minecraft/client/render/VertexConsumerProvider;Lnet/minecraft/client/font/TextRenderer$TextLayerType;II)I", at = @At("HEAD"), argsOnly = true)
    private Text silentium$protectTextDraw(Text text) {
        return NameProtectUtil.protectText(text);
    }

    @ModifyVariable(method = "draw(Lnet/minecraft/text/Text;FFIZLorg/joml/Matrix4f;Lnet/minecraft/client/render/VertexConsumerProvider;Lnet/minecraft/client/font/TextRenderer$TextLayerType;IIZ)I", at = @At("HEAD"), argsOnly = true)
    private Text silentium$protectTextDrawShadow(Text text) {
        return NameProtectUtil.protectText(text);
    }

    @ModifyVariable(method = "draw(Lnet/minecraft/text/OrderedText;FFIZLorg/joml/Matrix4f;Lnet/minecraft/client/render/VertexConsumerProvider;Lnet/minecraft/client/font/TextRenderer$TextLayerType;II)I", at = @At("HEAD"), argsOnly = true)
    private OrderedText silentium$protectOrderedDraw(OrderedText text) {
        return NameProtectUtil.protectOrderedText(text);
    }

    @ModifyVariable(method = "drawWithOutline", at = @At("HEAD"), argsOnly = true)
    private OrderedText silentium$protectOutline(OrderedText text) {
        return NameProtectUtil.protectOrderedText(text);
    }

    @ModifyVariable(method = "getWidth(Ljava/lang/String;)I", at = @At("HEAD"), argsOnly = true)
    private String silentium$protectStringWidth(String text) {
        return NameProtectUtil.protectString(text);
    }

    @ModifyVariable(method = "getWidth(Lnet/minecraft/text/StringVisitable;)I", at = @At("HEAD"), argsOnly = true)
    private StringVisitable silentium$protectVisitableWidth(StringVisitable text) {
        if (text instanceof Text realText) {
            return NameProtectUtil.protectText(realText);
        }

        String raw = text.getString();
        String protectedRaw = NameProtectUtil.protectString(raw);
        return raw.equals(protectedRaw) ? text : Text.literal(protectedRaw);
    }

    @ModifyVariable(method = "getWidth(Lnet/minecraft/text/OrderedText;)I", at = @At("HEAD"), argsOnly = true)
    private OrderedText silentium$protectOrderedWidth(OrderedText text) {
        return NameProtectUtil.protectOrderedText(text);
    }
}
