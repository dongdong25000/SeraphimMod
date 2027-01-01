package com.seraphim.mod.client;

import com.seraphim.mod.SeraphimMod;
import com.seraphim.mod.menu.SecretMechanismMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

// 隐藏机关储物界面：三层 3×3 横排（层间以竖向槽线分隔，上方标注 1/2/3 层），下方为玩家物品栏
public class SecretMechanismScreen extends AbstractContainerScreen<SecretMechanismMenu> {
    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(SeraphimMod.MOD_ID, "textures/gui/secret_mechanism.png");

    public SecretMechanismScreen(SecretMechanismMenu menu, net.minecraft.world.entity.player.Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = 232;
        this.imageHeight = 176;
    }

    // 1.21.1 的 AbstractContainerScreen.render 不会代调 renderTooltip，必须像原版箱子/背包界面一样由子类在 render 末尾调用
    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        super.render(guiGraphics, mouseX, mouseY, partialTick);
        this.renderTooltip(guiGraphics, mouseX, mouseY);
    }

    @Override
    protected void renderBg(GuiGraphics guiGraphics, float partialTick, int mouseX, int mouseY) {
        // 贴图尺寸不是 256×256，必须显式传入实际宽高，否则 blit 会按默认 256 尺寸采样导致槽位错位与回绕
        guiGraphics.blit(TEXTURE, leftPos, topPos, 0.0F, 0.0F, imageWidth, imageHeight, imageWidth, imageHeight);
    }

    @Override
    protected void renderLabels(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        guiGraphics.drawString(font, title, 8, 6, 0x404040, false);
        for (int layer = 0; layer < 3; layer++) {
            int x = SecretMechanismMenu.SLOT_X0 + layer * SecretMechanismMenu.LAYER_STEP_X + 26;
            guiGraphics.drawCenteredString(font, Component.literal(String.valueOf(layer + 1)), x, 72, 0x6B6B6B);
        }
        guiGraphics.drawString(font, playerInventoryTitle, SecretMechanismMenu.INV_X0, 84, 0x404040, false);
    }
}
