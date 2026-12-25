package net.augustus.ui.irc;

import net.augustus.ClientManagers;
import net.augustus.clickgui.ClickGuiWindow;
import net.augustus.clickgui.NewPanelChrome;
import net.augustus.clickgui.components.TextFieldComponent;
import net.augustus.discord.Discord;
import net.augustus.font.CustomFontUtil;
import net.augustus.font.FontManager;
import net.augustus.modules.render.ClickGui;
import net.augustus.render.RenderUtil;
import net.augustus.settings.StringInputMode;
import net.augustus.ui.widgets.SmoothScrollBar;
import net.augustus.utils.audio.ClientSounds;
import net.augustus.utils.render.ColorUtil;
import net.augustus.utils.shader.RoundRectShader;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.util.EnumChatFormatting;
import org.lwjgl.opengl.GL11;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

public class IrcChatPanel extends ClickGuiWindow {
   private static final int PADDING = 15;
   private static final int MESSAGES_TOP = 40;
   private static final int INPUT_AREA_HEIGHT = 56;
   private static final int LINE_SPACING = 4;
   private static final int SCROLL_BAR_WIDTH = 10;
   private static final int MAX_MESSAGE_LENGTH = 256;
   private static final long STATUS_DURATION_MS = 3000L;
   private static final int MAX_MESSAGES = 100;
   private static final String COLOR_CODE_CHARS = "0123456789abcdef";
   private static final int[] COLOR_CODES = {
      0x000000, 0x0000AA, 0x00AA00, 0x00AAAA, 0xAA0000, 0xAA00AA, 0xFFAA00, 0xAAAAAA,
      0x555555, 0x5555FF, 0x55FF55, 0x55FFFF, 0xFF5555, 0xFF55FF, 0xFFFF55, 0xFFFFFF
   };

   private final CustomFontUtil messageFont;
   private final CustomFontUtil inputFont;
   private final TextFieldComponent inputField;
   private final SmoothScrollBar scrollBar;
   private final List<String> messages = new CopyOnWriteArrayList<>();
   private volatile int messagesVersion = 0;
   private int scrollOffset;
   private boolean stickToBottom;
   private List<String> wrappedLines;
   private int wrappedVersion;
   private float wrappedWidth;
   private String statusMessage;
   private long statusTime;
   private int boxLeft;
   private int boxTop;
   private int boxRight;
   private int boxBottom;
   private int sendLeft;
   private int sendRight;

   public IrcChatPanel(String title, int x, int y, int width, int height) {
      super(title, x, y, width, height);
      this.messageFont = FontManager.consolas30;
      this.inputFont = FontManager.consolas30TextField;
      this.inputField = new TextFieldComponent("", StringInputMode.DEFAULT);
      this.scrollBar = new SmoothScrollBar();
      this.scrollOffset = 0;
      this.stickToBottom = true;
      this.wrappedLines = new ArrayList<>();
      this.wrappedVersion = -1;
      this.wrappedWidth = -1.0F;
      this.closeWindow();
      Discord.getInstance().setChatListener(this::addMessage);
   }

   public void addMessage(String line) {
      this.messages.add(line);
      while (this.messages.size() > MAX_MESSAGES) {
         this.messages.remove(0);
      }

      this.messagesVersion++;
   }

   public boolean isInputFocused() {
      return this.isVisible() && this.inputField.isFocused();
   }

   public void unfocusInput() {
      this.inputField.setFocused(false);
   }

   @Override
   public void closeWindow() {
      super.closeWindow();
      if (this.inputField != null) {
         this.inputField.setFocused(false);
      }
   }

   private void drawNewWindowBody(int mouseX, int mouseY) {
      this.drawNewStatus();
      int inputTop = this.getHeight() - 66;
      RoundRectShader.getInstance().drawRoundedRect2(16.0F, (float)inputTop, (float)(this.getWidth() - 32), 1.0F, 0.0F, NewPanelChrome.LINE);
      this.drawNewMessages(mouseX, mouseY, inputTop);
      this.drawNewInput(mouseX, mouseY);
   }

   private void drawNewStatus() {
      String text;
      int dotColor;
      if (this.statusMessage != null && System.currentTimeMillis() - this.statusTime < STATUS_DURATION_MS) {
         text = this.statusMessage;
         dotColor = NewPanelChrome.RED;
      } else {
         boolean online = Discord.getInstance().isConnectedIRCChat();
         text = online ? "Online" : "Offline";
         dotColor = online ? 0xFF55C878 : 0xFF777474;
      }

      CustomFontUtil font = FontManager.rubikGuiSmall;
      int maxTextWidth = Math.max(48, this.getWidth() - 118 - 200);
      while (text.length() > 3 && font.getStringWidth(text) > (float)maxTextWidth) {
         text = text.substring(0, text.length() - 4) + "...";
      }

      int textWidth = (int)font.getStringWidth(text);
      int pillWidth = textWidth + 26;
      int pillRight = this.getWidth() - 118;
      int pillLeft = pillRight - pillWidth;
      int pillTop = 15;
      int pillHeight = 22;
      RoundRectShader shader = RoundRectShader.getInstance();
      int pillBg = dotColor == 0xFF55C878 ? 0xFF1C2E24 : dotColor == NewPanelChrome.RED ? 0xFF3B2424 : 0xFF2B2A2A;
      shader.drawRoundedRect2((float)pillLeft, (float)pillTop, (float)pillWidth, (float)pillHeight, 11.0F, pillBg);
      shader.drawRoundedRect2((float)(pillLeft + 9), (float)(pillTop + 8), 6.0F, 6.0F, 3.0F, dotColor);
      font.drawString(text, pillLeft + 19, pillTop + (pillHeight - (int)font.getFontHeight()) / 2 + 1, NewPanelChrome.TEXT_DIM);
   }

   private void drawNewMessages(int mouseX, int mouseY, int inputTop) {
      int left = 18;
      int right = this.getWidth() - 30;
      int top = 66;
      int bottom = inputTop - 10;
      int viewHeight = bottom - top;
      if (viewHeight <= 0) {
         return;
      }

      this.updateWrappedLines((float)(right - left));
      List<String> lines = this.wrappedLines;
      int lineHeight = (int)this.messageFont.getFontHeight() + LINE_SPACING + 1;
      int contentHeight = lines.size() * lineHeight;
      int maxScroll = Math.max(0, contentHeight - viewHeight);
      if (this.stickToBottom) {
         this.scrollOffset = -maxScroll;
      }

      this.scrollOffset = this.scrollBar
         .updateScrollOffset(contentHeight, top, bottom, this.scrollOffset, left, top, right - left, viewHeight, mouseX, mouseY);
      this.stickToBottom = this.scrollOffset <= -maxScroll;
      int barLeft = this.getWidth() - 18;
      this.scrollBar.drawVerticalBar(barLeft, top, barLeft + 5, bottom, top - this.scrollOffset, contentHeight, 0xFF4A4747);
      GL11.glEnable(GL11.GL_SCISSOR_TEST);
      RenderUtil.scissorRectScaled(
         (float)this.getX() + 14.0F, (float)(this.getY() + top), (float)(this.getX() + this.getWidth() - 14), (float)(this.getY() + bottom), 1.0
      );
      if (lines.isEmpty()) {
         boolean online = Discord.getInstance().isConnectedIRCChat();
         String title = online ? "No messages yet" : "IRC chat is offline";
         String subtitle = online ? "Say hello in the chat below" : "Enable IRC and IRC-Chat to start chatting";
         CustomFontUtil titleFont = FontManager.rubikGuiBold;
         CustomFontUtil small = FontManager.rubikGuiSmall;
         int centerY = top + viewHeight / 2;
         titleFont.drawString(title, this.getWidth() / 2.0F - titleFont.getStringWidth(title) / 2.0F, centerY - 18.0F, NewPanelChrome.TEXT_DIM);
         small.drawString(subtitle, this.getWidth() / 2.0F - small.getStringWidth(subtitle) / 2.0F, centerY + 6.0F, NewPanelChrome.MUTED);
      } else {
         float y = (float)(top + this.scrollOffset + Math.max(0, viewHeight - contentHeight));

         for (String line : lines) {
            if (y + (float)lineHeight >= (float)top && y <= (float)bottom) {
               this.drawColoredString(line, (float)left, y, 0xFFDDDADA);
            }

            y += (float)lineHeight;
         }
      }

      GL11.glDisable(GL11.GL_SCISSOR_TEST);
   }

   private void drawNewInput(int mouseX, int mouseY) {
      if (this.inputField.getText().length() > MAX_MESSAGE_LENGTH) {
         this.inputField.setText(this.inputField.getText().substring(0, MAX_MESSAGE_LENGTH));
      }

      CustomFontUtil body = FontManager.rubikGuiBody;
      int fontHeight = (int)body.getFontHeight();
      int boxHeight = 42;
      this.boxLeft = 16;
      this.boxRight = this.getWidth() - 16;
      this.boxBottom = this.getHeight() - 14;
      this.boxTop = this.boxBottom - boxHeight;
      boolean focused = this.inputField.isFocused();
      boolean boxHovered = NewPanelChrome.inside(this.boxLeft, this.boxTop, this.boxRight, this.boxBottom, mouseX, mouseY);
      float hover = NewPanelChrome.animate("ircInputHover", boxHovered ? 1.0F : 0.0F, 18.0F);
      float focus = NewPanelChrome.animate("ircInputFocus", focused ? 1.0F : 0.0F, 18.0F);
      RoundRectShader shader = RoundRectShader.getInstance();
      int boxWidth = this.boxRight - this.boxLeft;
      shader.drawRoundedRect2((float)this.boxLeft, (float)this.boxTop, (float)boxWidth, (float)boxHeight, 9.0F, NewPanelChrome.INPUT_BG);
      int border = NewPanelChrome.mixColor(NewPanelChrome.LINE, 0xFF3A3939, hover);
      border = NewPanelChrome.mixColor(border, 0xFF3E83AE, focus);
      shader.drawRoundedOutline2((float)this.boxLeft + 0.5F, (float)this.boxTop + 0.5F, (float)boxWidth - 1.0F, (float)boxHeight - 1.0F, 8.5F, 1.0F, border);
      String sendText = "Send";
      int sendTextWidth = (int)body.getStringWidth(sendText);
      int pillWidth = Math.max(58, sendTextWidth + 26);
      int pillHeight = 28;
      this.sendRight = this.boxRight - 7;
      this.sendLeft = this.sendRight - pillWidth;
      int pillTop = this.boxTop + (boxHeight - pillHeight) / 2;
      boolean sendHovered = NewPanelChrome.inside(this.sendLeft, pillTop, this.sendRight, pillTop + pillHeight, mouseX, mouseY);
      float sendHover = NewPanelChrome.animate("ircSendHover", sendHovered ? 1.0F : 0.0F, 18.0F);
      boolean hasText = !this.inputField.getText().trim().isEmpty();
      int sendFill = hasText ? NewPanelChrome.mixColor(NewPanelChrome.ACCENT, 0xFF58B4EC, sendHover) : NewPanelChrome.mixColor(0xFF2C2B2B, 0xFF383737, sendHover);
      shader.drawRoundedRect2((float)this.sendLeft, (float)pillTop, (float)pillWidth, (float)pillHeight, 7.0F, sendFill);
      int sendColor = hasText ? 0xFFFFFFFF : NewPanelChrome.MUTED;
      body.drawString(sendText, this.sendLeft + (pillWidth - sendTextWidth) / 2, pillTop + (pillHeight - fontHeight) / 2 + 1, sendColor);
      int textLeft = this.boxLeft + 14;
      int textRight = this.sendLeft - 10;
      int innerWidth = textRight - textLeft;
      int textY = this.boxTop + (boxHeight - fontHeight) / 2 + 1;
      if (this.inputField.getText().isEmpty() && !focused) {
         body.drawString("Type a message...", textLeft, textY, NewPanelChrome.MUTED);
      }

      GL11.glEnable(GL11.GL_SCISSOR_TEST);
      RenderUtil.scissorRectScaled(
         (float)(this.getX() + textLeft - 2), (float)(this.getY() + this.boxTop), (float)(this.getX() + textRight), (float)(this.getY() + this.boxBottom), 1.0
      );
      int overflow = Math.max(0, this.inputField.getTextWidth() + 4 - innerWidth);
      this.inputField.drawTextField(textLeft - overflow, textY, innerWidth, fontHeight, body, 0xFFE8E6E6);
      GL11.glDisable(GL11.GL_SCISSOR_TEST);
   }

   @Override
   public void drawWindow(int mouseX, int mouseY, float partialTicks) {
      if (!this.isVisible()) {
         this.inputField.setFocused(false);
      }

      if (NewPanelChrome.isNewMode()) {
         NewPanelChrome.render(this, mouseX, mouseY, "IRC Chat", (mx, my) -> this.drawNewWindowBody(mx, my));
         return;
      }

      super.drawWindow(mouseX, mouseY, partialTicks);
      if (!this.isVisible()) {
         this.inputField.setFocused(false);
      }

      if (!this.isRendered()) {
         return;
      }

      ScaledResolution sr = new ScaledResolution(mc);
      GL11.glPushMatrix();
      GL11.glScaled(1.0 / (double)sr.getScaleFactor(), 1.0 / (double)sr.getScaleFactor(), 1.0);
      mouseX *= sr.getScaleFactor();
      mouseY *= sr.getScaleFactor();
      GL11.glPushMatrix();
      mouseX -= this.getX();
      mouseY -= this.getY();
      GL11.glTranslatef((float)this.getX(), (float)this.getY(), 0.0F);
      ClickGui clickGui = ClientManagers.moduleManager.clickGui;
      int headerColor = clickGui.headerColor.getColorInt((byte)0);
      int textColor = clickGui.textColor.getColorInt((byte)0);
      int inputTop = this.getHeight() - INPUT_AREA_HEIGHT;
      RenderUtil.drawRect3(0, inputTop - 1, this.getWidth(), inputTop + 1, headerColor);
      this.drawClassicOutline();
      this.drawStatus(textColor);
      GL11.glEnable(GL11.GL_SCISSOR_TEST);
      this.drawMessages(mouseX, mouseY, textColor, headerColor, inputTop);
      this.drawInput(mouseX, mouseY, textColor, headerColor, inputTop);
      GL11.glDisable(GL11.GL_SCISSOR_TEST);
      GL11.glPopMatrix();
      GL11.glPopMatrix();
   }

   private void drawStatus(int textColor) {
      String text;
      int color;
      if (this.statusMessage != null && System.currentTimeMillis() - this.statusTime < STATUS_DURATION_MS) {
         text = this.statusMessage;
         color = 0xFFED4245;
      } else {
         boolean online = Discord.getInstance().isConnectedIRCChat();
         text = online ? "Online" : "Offline";
         color = online ? 0xFF55FF55 : ColorUtil.applyAlphaMask(textColor, 140);
      }

      float x = Math.max(this.getWidth() / 2.0F - this.messageFont.getStringWidth(text) / 2.0F, 150.0F);
      if (x + this.messageFont.getStringWidth(text) < this.getWidth() - 145) {
         this.messageFont.drawString(text, (double)x, 8.0, color);
      }
   }

   private void drawMessages(int mouseX, int mouseY, int textColor, int headerColor, int inputTop) {
      int left = PADDING;
      int right = this.getWidth() - PADDING - SCROLL_BAR_WIDTH - 8;
      int top = MESSAGES_TOP;
      int bottom = inputTop - 8;
      int viewHeight = bottom - top;
      if (viewHeight <= 0) {
         return;
      }

      this.updateWrappedLines((float)(right - left));
      List<String> lines = this.wrappedLines;
      int lineHeight = (int)this.messageFont.getFontHeight() + LINE_SPACING;
      int contentHeight = lines.size() * lineHeight;
      int maxScroll = Math.max(0, contentHeight - viewHeight);
      if (this.stickToBottom) {
         this.scrollOffset = -maxScroll;
      }

      this.scrollOffset = this.scrollBar.updateScrollOffset(contentHeight, top, bottom, this.scrollOffset, 0, top, this.getWidth(), viewHeight, mouseX, mouseY);
      this.stickToBottom = this.scrollOffset <= -maxScroll;
      RenderUtil.scissorRectScaled((float)this.getX(), (float)(this.getY() + top), (float)(this.getX() + this.getWidth()), (float)(this.getY() + bottom), 1.0);
      if (lines.isEmpty()) {
         String text = Discord.getInstance().isConnectedIRCChat() ? "No messages yet" : "IRC chat is offline (enable IRC and IRC-Chat)";
         float x = this.getWidth() / 2.0F - this.messageFont.getStringWidth(text) / 2.0F;
         float y = top + viewHeight / 2.0F - this.messageFont.getFontHeight() / 2.0F;
         this.messageFont.drawString(text, (double)x, (double)y, ColorUtil.applyAlphaMask(textColor, 140));
         return;
      }

      float y = (float)(top + this.scrollOffset + Math.max(0, viewHeight - contentHeight));
      for (String line : lines) {
         if (y + (float)lineHeight >= (float)top && y <= (float)bottom) {
            this.drawColoredString(line, (float)left, y, textColor);
         }

         y += (float)lineHeight;
      }

      int barRight = this.getWidth() - PADDING;
      this.scrollBar.drawVerticalBar(barRight - SCROLL_BAR_WIDTH, top, barRight, bottom, top - this.scrollOffset, contentHeight, headerColor);
   }

   private void drawInput(int mouseX, int mouseY, int textColor, int headerColor, int inputTop) {
      if (this.inputField.getText().length() > MAX_MESSAGE_LENGTH) {
         this.inputField.setText(this.inputField.getText().substring(0, MAX_MESSAGE_LENGTH));
      }

      int fontHeight = (int)this.inputFont.getFontHeight();
      int boxHeight = fontHeight + 14;
      this.boxLeft = PADDING;
      this.boxRight = this.getWidth() - PADDING;
      this.boxTop = inputTop + (INPUT_AREA_HEIGHT - boxHeight) / 2;
      this.boxBottom = this.boxTop + boxHeight;
      boolean focused = this.inputField.isFocused();
      RenderUtil.drawRoundedRect(
         (float)this.boxLeft, (float)this.boxTop, (float)this.boxRight, (float)this.boxBottom, 6.0F, 1, ColorUtil.applyAlphaMask(headerColor, focused ? 200 : 120)
      );
      String sendText = "Send";
      int sendWidth = (int)this.inputFont.getStringWidth(sendText);
      this.sendRight = this.boxRight - 4;
      this.sendLeft = this.sendRight - sendWidth - 16;
      int textY = this.boxTop + (boxHeight - fontHeight) / 2;
      int sendColor = RenderUtil.getHoveredColor(textColor, 0.2, mouseX, mouseY, this.sendLeft, this.boxTop, this.sendRight - this.sendLeft, boxHeight);
      RenderUtil.scissorRectScaled((float)this.getX(), (float)(this.getY() + this.boxTop), (float)(this.getX() + this.getWidth()), (float)(this.getY() + this.boxBottom), 1.0);
      this.inputFont.drawString(sendText, (double)(this.sendLeft + 8), (double)textY, sendColor);
      int textLeft = this.boxLeft + 10;
      int textRight = this.sendLeft - 6;
      int innerWidth = textRight - textLeft;
      RenderUtil.scissorRectScaled((float)(this.getX() + textLeft - 2), (float)(this.getY() + this.boxTop), (float)(this.getX() + textRight), (float)(this.getY() + this.boxBottom), 1.0);
      if (this.inputField.getText().isEmpty() && !focused) {
         this.inputFont.drawString("Type a message...", (double)textLeft, (double)textY, ColorUtil.applyAlphaMask(textColor, 120));
      }

      int overflow = Math.max(0, this.inputField.getTextWidth() + 4 - innerWidth);
      this.inputField.drawTextField(textLeft - overflow, textY, innerWidth, fontHeight, this.inputFont, textColor);
   }

   private void updateWrappedLines(float maxWidth) {
      int version = this.messagesVersion;
      if (version == this.wrappedVersion && maxWidth == this.wrappedWidth) {
         return;
      }

      List<String> lines = new ArrayList<>();
      for (String message : this.messages) {
         lines.addAll(this.wrapLine(message, maxWidth));
      }

      this.wrappedLines = lines;
      this.wrappedVersion = version;
      this.wrappedWidth = maxWidth;
   }

   private List<String> wrapLine(String text, float maxWidth) {
      List<String> lines = new ArrayList<>();
      String activeColor = "";
      StringBuilder line = new StringBuilder();
      boolean lineEmpty = true;
      float lineWidth = 0.0F;

      for (String word : text.split(" ", -1)) {
         String token = lineEmpty ? word : " " + word;
         float tokenWidth = this.visibleWidth(token);
         if (!lineEmpty && lineWidth + tokenWidth > maxWidth) {
            lines.add(line.toString());
            line = new StringBuilder(activeColor);
            lineEmpty = true;
            lineWidth = 0.0F;
            token = word;
            tokenWidth = this.visibleWidth(word);
         }

         if (lineWidth + tokenWidth <= maxWidth) {
            line.append(token);
            lineEmpty = lineEmpty && this.visibleWidth(token) == 0.0F;
            lineWidth += tokenWidth;
            activeColor = updateColor(activeColor, token);
            continue;
         }

         for (int i = 0; i < token.length(); i++) {
            char ch = token.charAt(i);
            if (ch == '\u00a7' && i + 1 < token.length()) {
               String code = token.substring(i, i + 2);
               line.append(code);
               activeColor = updateColor(activeColor, code);
               i++;
               continue;
            }

            float charWidth = this.messageFont.getStringWidth(String.valueOf(ch));
            if (!lineEmpty && lineWidth + charWidth > maxWidth) {
               lines.add(line.toString());
               line = new StringBuilder(activeColor);
               lineWidth = 0.0F;
            }

            line.append(ch);
            lineEmpty = false;
            lineWidth += charWidth;
         }
      }

      lines.add(line.toString());
      return lines;
   }

   private float visibleWidth(String text) {
      String plain = EnumChatFormatting.getTextWithoutFormattingCodes(text);
      return plain.isEmpty() ? 0.0F : this.messageFont.getStringWidth(plain);
   }

   private static String updateColor(String activeColor, String text) {
      for (int i = 0; i < text.length() - 1; i++) {
         if (text.charAt(i) == '\u00a7') {
            char code = Character.toLowerCase(text.charAt(i + 1));
            if (COLOR_CODE_CHARS.indexOf(code) >= 0) {
               activeColor = "\u00a7" + code;
            } else if (code == 'r') {
               activeColor = "";
            }

            i++;
         }
      }

      return activeColor;
   }

   private void drawColoredString(String text, float x, float y, int defaultColor) {
      int color = defaultColor;
      StringBuilder segment = new StringBuilder();
      for (int i = 0; i < text.length(); i++) {
         char ch = text.charAt(i);
         if (ch == '\u00a7' && i + 1 < text.length()) {
            x = this.drawSegment(segment, x, y, color);
            char code = Character.toLowerCase(text.charAt(++i));
            int index = COLOR_CODE_CHARS.indexOf(code);
            if (index >= 0) {
               color = 0xFF000000 | COLOR_CODES[index];
            } else if (code == 'r') {
               color = defaultColor;
            }

            continue;
         }

         segment.append(ch);
      }

      this.drawSegment(segment, x, y, color);
   }

   private float drawSegment(StringBuilder segment, float x, float y, int color) {
      if (segment.length() == 0) {
         return x;
      }

      String text = segment.toString();
      segment.setLength(0);
      this.messageFont.drawString(text, (double)x, (double)y, color);
      return x + this.messageFont.getStringWidth(text);
   }

   private void sendMessage() {
      String text = this.inputField.getText().trim();
      if (text.isEmpty()) {
         return;
      }

      String error = Discord.getInstance().trySendIrcMessage(text);
      if (error != null) {
         this.statusMessage = error;
         this.statusTime = System.currentTimeMillis();
         return;
      }

      this.inputField.setText("");
      this.statusMessage = null;
      this.stickToBottom = true;
      ClientSounds.playSound(ClientSounds.AUGUSTUS_TEXTURE);
   }

   @Override
   public void mouseClicked(int mouseX, int mouseY, int mouseButton) throws IOException {
      if (!this.isVisible()) {
         return;
      }

      int x;
      int y;
      if (NewPanelChrome.isNewMode()) {
         int[] local = NewPanelChrome.mouseClicked(this, mouseX, mouseY, mouseButton);
         if (!this.isVisible()) {
            this.inputField.setFocused(false);
            return;
         }

         x = local[0];
         y = local[1];
      } else {
         super.mouseClicked(mouseX, mouseY, mouseButton);
         if (!this.isVisible()) {
            this.inputField.setFocused(false);
            return;
         }

         ScaledResolution sr = new ScaledResolution(mc);
         x = mouseX * sr.getScaleFactor() - this.getX();
         y = mouseY * sr.getScaleFactor() - this.getY();
      }

      this.scrollBar.mouseClicked(x, y, mouseButton);
      boolean overBox = x >= this.boxLeft && x < this.boxRight && y >= this.boxTop && y < this.boxBottom;
      if (!overBox) {
         this.inputField.setFocused(false);
         return;
      }

      if (mouseButton == 0 && x >= this.sendLeft && x < this.sendRight) {
         this.sendMessage();
         this.inputField.setFocused(true);
         return;
      }

      if (this.inputField.isFocused()) {
         this.inputField.mouseClicked(x, y, mouseButton);
      }

      this.inputField.setFocused(true);
   }

   @Override
   public void mouseReleased(int mouseX, int mouseY, int state) {
      if (this.isVisible()) {
         super.mouseReleased(mouseX, mouseY, state);
      }

      this.scrollBar.mouseReleased(mouseX, mouseY, state);
   }

   @Override
   public void mouseClickMove(int mouseX, int mouseY, int clickedMouseButton, long timeSinceLastClick) {
      if (this.isVisible()) {
         super.mouseClickMove(mouseX, mouseY, clickedMouseButton, timeSinceLastClick);
      }
   }

   @Override
   public void keyTyped(char typedChar, int keyCode) throws IOException {
      if (!this.isInputFocused()) {
         return;
      }

      if (keyCode == 28 || keyCode == 156) {
         this.sendMessage();
         return;
      }

      this.inputField.keyTyped(typedChar, keyCode);
   }
}
