package com.mbeumo.footballdisco;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.MultiLineTextWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.client.gui.GuiGraphics;
/**
 * Client-only helpers: opens the irreversible-warning screen.
 * This class is ONLY loaded on the client (the call site is guarded by level.isClientSide()),
 * so a dedicated server never touches the client GUI classes.
 */
public final class ClientEvents {
    private ClientEvents() {
    }

    /** Called from PlayerPortraitBlock when the Mbeumo block is pressed with an empty hand. */
    public static void openWarningScreen() {
        Minecraft mc = Minecraft.getInstance();
        mc.setScreen(new WarningScreen());
    }

    /**
     * Irreversible-warning screen. There is deliberately NO undo / restore button
     * and no automatic backup here: only "Cancel" and "Start forever".
     */
    public static final class WarningScreen extends Screen {
        private static final Component TITLE = Component.literal(
                "§c§lВНИМАНИЕ: НЕОБРАТИМО!");
        private static final Component BODY = Component.literal(
                "§eВы собираетесь запустить АДСКУЮ ФУТБОЛЬНУЮ ДИСКОТЕКУ.\n\n"
                        + "§cМир будет НАВСЕГДА изменён и НЕ сможет вернуться в прежнее состояние.\n"
                        + "§cОтмены, отката и автоматического бэкапа НЕТ.\n\n"
                        + "§aСделайте копию папки сохранения вручную ЗАРАНЕЕ, если она вам дорога.");

        public WarningScreen() {
            super(TITLE);
        }

        @Override
        protected void init() {
            super.init();
            int centerX = this.width / 2;
            int bodyY = 70;
            MultiLineTextWidget widget = new MultiLineTextWidget(centerX - 170, bodyY, BODY, this.font).setMaxWidth(340);
            this.addRenderableWidget(widget);

            int buttonY = Math.min(this.height - 50, bodyY + 170);
            this.addRenderableWidget(Button.builder(
                    Component.literal("§c§lЗапустить НАВСЕГДА"),
                    b -> this.startForever()
            ).bounds(centerX - 160, buttonY, 155, 20).build());

            this.addRenderableWidget(Button.builder(
                    Component.literal("Отмена"),
                    b -> this.onClose()
            ).bounds(centerX + 5, buttonY, 155, 20).build());
        }

        private void startForever() {
            DiscoNetwork.sendStartRequest(true);
            this.onClose();
        }

        @Override
        public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            // NOTE: do NOT call renderBackground() here. In 1.21.11 Screen.renderWithTooltipAndSubtitles
            // already renders the (blurred) background before calling render(); calling it again would
            // blur twice in one frame and crash with "Can only blur once per frame".
            super.render(graphics, mouseX, mouseY, partialTick);
            int centerX = this.width / 2;
            graphics.drawCenteredString(this.font, TITLE, centerX, 25, 0xFFFFFF);
        }

        @Override
        public boolean isPauseScreen() {
            return true;
        }
    }
}
