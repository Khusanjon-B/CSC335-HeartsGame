package com.green.controller;

import com.green.Player;
import com.green.cards.CardImages;
import javafx.fxml.FXML;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.Button;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.TextAlignment;

public class GameController extends Controller {
    private static final String[] SAMPLE_HAND = {
        "7C", "JC", "3D", "6D", "QD", "2S", "5S", "8S", "10S", "2H", "3H", "4H", "JH"
    };
    private static final double CARD_WIDTH = 42;
    private static final double HAND_STEP = 46;
    private static final double HAND_X = 83;
    private static final double HAND_Y = 300;

    @FXML
    private Canvas gameTableCanvas;
    @FXML
    private Button backButton;

    private int hoveredCard = -1;
    private int selectedCard = -1;

    @Override
    public void setApp(com.green.App app) {
        super.setApp(app);
        Player player = Player.getCurrentPlayer();
        if (player != null && player.getLobbyId() != 0) {
            backButton.setVisible(false);
            backButton.setManaged(false);
        }
    }

    @FXML
    private void initialize() {
        gameTableCanvas.setOnMouseMoved(event -> {
            int card = handCardAt(event.getX(), event.getY());
            if (card != hoveredCard) {
                hoveredCard = card;
                drawTable();
            }
        });
        gameTableCanvas.setOnMouseExited(event -> {
            hoveredCard = -1;
            drawTable();
        });
        gameTableCanvas.setOnMouseClicked(event -> {
            int card = handCardAt(event.getX(), event.getY());
            if (card >= 0) {
                selectedCard = selectedCard == card ? -1 : card;
                drawTable();
            }
        });
        drawTable();
    }

    @FXML
    private void returnFromDemo() {
        app.loadPage(Player.getCurrentPlayer() == null ? "login.fxml" : "mainMenu.fxml");
    }

    private int handCardAt(double x, double y) {
        double cardHeight = CardImages.imageFor(SAMPLE_HAND[0], CARD_WIDTH).getHeight();
        if (y < HAND_Y - 10 || y > HAND_Y + cardHeight) {
            return -1;
        }
        int index = (int) Math.floor((x - HAND_X) / HAND_STEP);
        if (index < 0 || index >= SAMPLE_HAND.length) {
            return -1;
        }
        double cardX = HAND_X + index * HAND_STEP;
        return x <= cardX + CARD_WIDTH ? index : -1;
    }

    private void drawTable() {
        GraphicsContext graphics = gameTableCanvas.getGraphicsContext2D();
        double width = gameTableCanvas.getWidth();
        double height = gameTableCanvas.getHeight();

        graphics.setFill(Color.web("#16352c"));
        graphics.fillRect(0, 0, width, height);
        graphics.setFill(Color.web("#236b49"));
        graphics.fillOval(85, 43, 590, 244);
        graphics.setStroke(Color.web("#d3ae62"));
        graphics.setLineWidth(3);
        graphics.strokeOval(85, 43, 590, 244);

        drawCaption(graphics, "DEMO TABLE | UI PREVIEW ONLY", 380, 18, 12, Color.web("#f4d98a"));
        drawSeat(graphics, "Player 2", "0 pts", 313, 28);
        drawSeat(graphics, "Player 3", "0 pts", 18, 139);
        drawSeat(graphics, "Player 4", "0 pts", 610, 139);
        drawCaption(graphics, "YOU | 0 PTS", 380, 282, 10, Color.web("#f4d98a"));

        drawCardBack(graphics, 363, 67, 24, 34);
        drawCardBack(graphics, 152, 165, 24, 34);
        drawCardBack(graphics, 584, 165, 24, 34);

        drawCaption(graphics, "TRICK 1 - 2C LEADS", 380, 99, 12, Color.WHITE);
        drawFaceCard(graphics, "2C", 357, 108);
        drawFaceCard(graphics, "9C", 310, 157);
        drawFaceCard(graphics, "KC", 357, 196);
        drawFaceCard(graphics, "4C", 404, 157);

        drawCaption(graphics, "YOUR HAND - CLICK A CARD TO HIGHLIGHT", 380, 294, 11,
            Color.web("#f4d98a"));
        for (int i = 0; i < SAMPLE_HAND.length; i++) {
            double y = HAND_Y;
            if (i == selectedCard) {
                y -= 9;
            } else if (i == hoveredCard) {
                y -= 5;
            }
            double x = HAND_X + i * HAND_STEP;
            graphics.drawImage(CardImages.imageFor(SAMPLE_HAND[i], CARD_WIDTH), x, y);
            if (i == selectedCard) {
                graphics.setStroke(Color.web("#f4d98a"));
                graphics.setLineWidth(2);
                graphics.strokeRoundRect(x - 2, y - 2, CARD_WIDTH + 4,
                    CardImages.imageFor(SAMPLE_HAND[i], CARD_WIDTH).getHeight() + 4, 6, 6);
            }
        }
        drawCaption(graphics, "Card selection is visual only; no game or lobby actions are connected.",
            380, 375, 10, Color.web("#c8d6cf"));
    }

    private void drawSeat(GraphicsContext graphics, String name, String score,
                          double x, double y) {
        graphics.setFill(Color.web("#174e38"));
        graphics.fillRoundRect(x, y, 134, 38, 12, 12);
        graphics.setStroke(Color.web("#9ab6a5"));
        graphics.setLineWidth(1);
        graphics.strokeRoundRect(x, y, 134, 38, 12, 12);
        graphics.setTextAlign(TextAlignment.LEFT);
        graphics.setFont(Font.font("System", 12));
        graphics.setFill(Color.WHITE);
        graphics.fillText(name, x + 12, y + 16);
        graphics.setFont(Font.font("System", 10));
        graphics.setFill(Color.web("#d9e8dd"));
        graphics.fillText(score, x + 12, y + 30);
    }

    private void drawCardBack(GraphicsContext graphics, double x, double y,
                              double width, double height) {
        graphics.setFill(Color.web("#a83232"));
        graphics.fillRoundRect(x, y, width, height, 5, 5);
        graphics.setStroke(Color.web("#f4d98a"));
        graphics.setLineWidth(1);
        graphics.strokeRoundRect(x + 2, y + 2, width - 4, height - 4, 3, 3);
        graphics.strokeLine(x + 5, y + 6, x + width - 5, y + height - 6);
        graphics.strokeLine(x + width - 5, y + 6, x + 5, y + height - 6);
    }

    private void drawFaceCard(GraphicsContext graphics, String card, double x, double y) {
        graphics.drawImage(CardImages.imageFor(card, 44), x, y);
    }

    private void drawCaption(GraphicsContext graphics, String text, double centerX,
                             double baselineY, double fontSize, Color color) {
        graphics.setFont(Font.font("System", fontSize));
        graphics.setFill(color);
        graphics.setTextAlign(TextAlignment.CENTER);
        graphics.fillText(text, centerX, baselineY);
    }
}
