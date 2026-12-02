package com.green.controller;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.green.App;
import com.green.MessageHandler;
import com.green.Player;
import com.green.RequestManager;
import com.green.cards.CardImages;
import com.green.game.HeartsGame;
import com.green.game.HeartsGame.PassPlan;
import com.green.game.HeartsGame.PlayResult;
import com.green.game.HeartsGame.PlayedCard;
import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Interpolator;
import javafx.animation.PauseTransition;
import javafx.animation.Timeline;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.fxml.FXML;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.TextAlignment;
import javafx.util.Duration;

import java.util.ArrayList;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public class GameController extends Controller {
    private static final double CARD_WIDTH = 42;
    private static final double CARD_HEIGHT = 62;
    private static final double HAND_STEP = 46;
    private static final double HAND_X = 83;
    private static final double HAND_Y = 300;
    private static final double TABLE_CARD_WIDTH = 44;
    private static final double ANIMATION_MILLIS = 420;

    @FXML
    private Canvas gameTableCanvas;
    @FXML
    private Button backButton;
    @FXML
    private Button passButton;
    @FXML
    private Button playButton;
    @FXML
    private Button playAgainButton;
    @FXML
    private Button leaveGameButton;
    @FXML
    private Button disbandButton;
    @FXML
    private Label tableTitle;

    private final Set<String> selectedCards = new LinkedHashSet<>();
    private final Set<String> hiddenHandCards = new LinkedHashSet<>();
    private final Set<String> hiddenTableCards = new LinkedHashSet<>();
    private final Set<String> collectingTableCards = new LinkedHashSet<>();
    private final Set<String> disconnectedPlayers = new LinkedHashSet<>();
    private final List<AnimationBatch> animationBatches = new ArrayList<>();
    private final List<Animation> activeAnimations = new ArrayList<>();
    private final Deque<JsonObject> liveGameEvents = new ArrayDeque<>();
    private final int[] liveScores = {0, 0, 0, 0};
    private final int[] liveRoundPoints = {0, 0, 0, 0};

    private HeartsGame demoGame;
    private Player player;
    private boolean liveGame;
    private boolean livePassing;
    private boolean livePassed;
    private boolean liveMyTurn;
    private boolean liveGameOver;
    private boolean liveVoteSent;
    private boolean livePaused;
    private boolean requestPending;
    private int activeFlightBatches;
    private long actionSequence;
    private boolean processingLiveEvent;
    private boolean disposed;
    private int localSeat;
    private int liveRound = 1;
    private int liveTrick = 1;
    private int liveVotesNeeded = 4;
    private int hoveredCard = -1;
    private int liveCurrentSeat = -1;
    private int pendingPlayHandIndex = -1;
    private String pendingPlayCard;
    private String livePassDirection = "left";
    private String liveStatus = "";
    private String demoStatus = "";
    private String[] seatNames = {"You", "Player 2", "Player 3", "Player 4"};
    private List<String> liveHand = new ArrayList<>();
    private List<String> liveLegalCards = List.of();
    private List<String> liveVotes = List.of();
    private List<PlayedCard> liveTrickCards = new ArrayList<>();
    private int[] livePlaces = {0, 0, 0, 0};
    private boolean liveHeartsBroken;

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
        gameTableCanvas.setOnMouseClicked(event -> selectCardAt(event.getX(), event.getY()));
        drawTable();
    }

    @Override
    public void setApp(App app) {
        super.setApp(app);
        player = Player.getCurrentPlayer();
        liveGame = player != null && player.getLobbyId() != 0;
        if (liveGame) {
            localSeat = player.getPlayerNum() - 1;
            seatNames = player.getLobbyPlayers().toArray(String[]::new);
            tableTitle.setText("Hearts Table");
            backButton.setVisible(false);
            backButton.setManaged(false);
            liveStatus = "Waiting for the server to deal the cards.";
            MessageHandler.setGameEventHandler(this::handleGameEvent);
        } else {
            localSeat = 0;
            seatNames = new String[] {"You", "Player 2", "Player 3", "Player 4"};
            tableTitle.setText("Hearts Table Preview");
            demoGame = new HeartsGame();
            demoStatus = demoGame.phase() == HeartsGame.Phase.PASSING
                ? "Choose three cards to pass " + demoGame.passDirection() + "."
                : "Round " + demoGame.round() + " - your turn.";
        }
        updateControls();
        drawTable();
        if (!liveGame) {
            runDemoAiTurns();
        }
    }

    @Override
    public void dispose() {
        disposed = true;
        MessageHandler.setGameEventHandler(null);
        for (Animation animation : activeAnimations) {
            animation.stop();
        }
        activeAnimations.clear();
        animationBatches.clear();
        liveGameEvents.clear();
        activeFlightBatches = 0;
    }

    @FXML
    private void returnFromDemo() {
        app.loadPage(player == null ? "login.fxml" : "mainMenu.fxml");
    }

    @FXML
    private void passSelectedCards() {
        if (selectedCards.size() != 3 || requestPending) {
            return;
        }
        List<String> cards = List.copyOf(selectedCards);
        if (liveGame) {
            passLiveCards(cards);
        } else if (demoGame != null && demoGame.phase() == HeartsGame.Phase.PASSING) {
            passDemoCards(cards);
        }
    }

    @FXML
    private void playSelectedCard() {
        if (selectedCards.size() != 1 || requestPending) {
            return;
        }
        String card = selectedCards.iterator().next();
        if (liveGame) {
            playLiveCard(card);
        } else if (demoGame != null && demoGame.phase() == HeartsGame.Phase.PLAYING
                && demoGame.currentSeat() == 0) {
            playDemoCard(card);
        }
    }

    @FXML
    private void votePlayAgain() {
        if (!liveGame || !liveGameOver || liveVoteSent || requestPending) {
            return;
        }
        long sequence = ++actionSequence;
        requestPending = true;
        liveStatus = "Sending your play-again vote...";
        updateControls();
        drawTable();
        RequestManager.requestPlayAgain(true, response -> runOnUiThread(() -> {
            if (disposed || sequence != actionSequence) {
                return;
            }
            requestPending = false;
            if (!responseSucceeded(response)) {
                String error = responseError(response, "Could not submit your vote.");
                if (response.has("error") && response.get("error").isJsonPrimitive()
                        && response.getAsJsonPrimitive("error").isString()
                        && "ALREADY_VOTED".equals(response.get("error").getAsString())) {
                    liveVoteSent = true;
                }
                liveStatus = error;
            } else {
                liveVoteSent = true;
                if (response.has("votes") && response.get("votes").isJsonArray()) {
                    liveVotes = strings(response.getAsJsonArray("votes"));
                }
                if (response.has("needed")) {
                    liveVotesNeeded = response.get("needed").getAsInt();
                }
                liveStatus = "Play-again vote counted (" + liveVotes.size()
                    + "/" + liveVotesNeeded + ").";
            }
            updateControls();
            drawTable();
        }));
    }

    @FXML
    private void leaveLiveGame() {
        if (!liveGame || requestPending) {
            return;
        }
        long sequence = ++actionSequence;
        requestPending = true;
        liveStatus = "Leaving game...";
        updateControls();
        drawTable();
        RequestManager.requestLeaveLobby(response -> runOnUiThread(() -> {
            if (disposed || sequence != actionSequence) {
                return;
            }
            requestPending = false;
            if (responseSucceeded(response)) {
                finishLiveGame();
            } else {
                liveStatus = responseError(response, "Could not leave the game.");
                updateControls();
                drawTable();
            }
        }));
    }

    @FXML
    private void disbandPausedGame() {
        if (!liveGame || !livePaused || player == null || !player.isHost() || requestPending) {
            return;
        }
        long sequence = ++actionSequence;
        requestPending = true;
        liveStatus = "Disbanding paused game...";
        updateControls();
        drawTable();
        RequestManager.requestDisbandGame(response -> runOnUiThread(() -> {
            if (disposed || sequence != actionSequence) {
                return;
            }
            requestPending = false;
            if (responseSucceeded(response)) {
                finishLiveGame();
            } else {
                liveStatus = responseError(response, "Could not disband the game.");
                updateControls();
                drawTable();
            }
        }));
    }

    private void finishLiveGame() {
        if (player != null) {
            player.leaveGame();
        }
        MessageHandler.setGameEventHandler(null);
        app.loadPage("mainMenu.fxml");
    }

    private void finishLiveGame(String message) {
        Alert alert = new Alert(Alert.AlertType.INFORMATION, message);
        alert.setTitle("Hearts Game");
        alert.setHeaderText("The game has ended");
        alert.show();
        finishLiveGame();
    }

    private void selectCardAt(double x, double y) {
        int index = handCardAt(x, y);
        List<String> hand = currentHand();
        if (index < 0 || index >= hand.size()) {
            return;
        }
        String card = hand.get(index);
        if (!canSelect(card)) {
            return;
        }
        if (selectedCards.contains(card)) {
            selectedCards.remove(card);
        } else if (isPassing()) {
            if (selectedCards.size() < 3) {
                selectedCards.add(card);
            }
        } else {
            selectedCards.clear();
            selectedCards.add(card);
        }
        updateControls();
        drawTable();
    }

    private boolean canSelect(String card) {
        if (requestPending || activeFlightBatches > 0) {
            return false;
        }
        if (liveGame && (livePaused || liveGameOver)) {
            return false;
        }
        if (isPassing()) {
            return !liveGame || !livePassed;
        }
        if (liveGame) {
            return liveMyTurn && liveLegalCards.contains(card);
        }
        return demoGame != null && demoGame.phase() == HeartsGame.Phase.PLAYING
            && demoGame.currentSeat() == 0 && demoGame.legalCards(0).contains(card);
    }

    private boolean isPassing() {
        return liveGame ? livePassing
            : demoGame != null && demoGame.phase() == HeartsGame.Phase.PASSING;
    }

    private int handCardAt(double x, double y) {
        List<String> hand = currentHand();
        double cardHeight = hand.isEmpty() ? CARD_HEIGHT
            : CardImages.imageFor(hand.get(0), CARD_WIDTH).getHeight();
        if (y < HAND_Y - 10 || y > HAND_Y + cardHeight) {
            return -1;
        }
        int index = (int) Math.floor((x - HAND_X) / HAND_STEP);
        if (index < 0 || index >= hand.size()) {
            return -1;
        }
        double cardX = HAND_X + index * HAND_STEP;
        return x <= cardX + CARD_WIDTH ? index : -1;
    }

    private void passDemoCards(List<String> cards) {
        PassPlan plan;
        try {
            plan = demoGame.createPassPlan(cards);
        } catch (IllegalArgumentException | IllegalStateException exception) {
            demoStatus = exception.getMessage();
            drawTable();
            return;
        }
        List<Flight> flights = new ArrayList<>();
        for (int seat = 0; seat < 4; seat++) {
            int target = targetSeat(seat, demoGame.passDirection());
            List<String> outgoing = plan.outgoing().get(seat);
            for (String card : outgoing) {
                int handIndex = demoGame.hand(seat).indexOf(card);
                Point from = handPosition(seat, handIndex);
                Point to = seatAnchor(target);
                flights.add(new Flight(card, from.x(), from.y(), to.x(), to.y()));
            }
        }
        hiddenHandCards.addAll(cards);
        demoStatus = "Passing three cards " + demoGame.passDirection() + "...";
        updateControls();
        animateFlights(flights, () -> {
            demoGame.applyPassPlan(plan);
            hiddenHandCards.clear();
            selectedCards.clear();
            demoStatus = "Round " + demoGame.round() + " - Trick 1.";
            updateControls();
            drawTable();
            runDemoAiTurns();
        });
        drawTable();
    }

    private void runDemoAiTurns() {
        if (disposed || liveGame || demoGame == null
                || demoGame.phase() != HeartsGame.Phase.PLAYING
                || demoGame.currentSeat() == 0) {
            if (!liveGame && demoGame != null && demoGame.phase() == HeartsGame.Phase.PLAYING
                    && demoGame.currentSeat() == 0) {
                demoStatus = "Your turn - choose a legal card.";
                updateControls();
                drawTable();
            }
            return;
        }

        int seat = demoGame.currentSeat();
        List<String> legal = demoGame.legalCards(seat);
        if (legal.isEmpty()) {
            demoStatus = "No legal move was available for " + seatNames[seat] + ".";
            drawTable();
            return;
        }
        String card = legal.get(0);
        int handIndex = demoGame.hand(seat).indexOf(card);
        PlayResult result = demoGame.playCard(seat, card);
        hiddenTableCards.add(tableCardKey(seat, card));
        Point from = handPosition(seat, handIndex);
        Point to = tableCardPosition(demoGame.trickCards().size() - 1);
        demoStatus = seatNames[seat] + " played " + card + ".";
        animateFlights(List.of(new Flight(card, from.x(), from.y(), to.x(), to.y())), () -> {
            hiddenTableCards.remove(tableCardKey(seat, card));
            drawTable();
            if (result.trickComplete()) {
                collectDemoTrick();
            } else {
                runDemoAiTurns();
            }
        });
        updateControls();
        drawTable();
    }

    private void playDemoCard(String card) {
        int handIndex = demoGame.hand(0).indexOf(card);
        if (handIndex < 0 || !demoGame.legalCards(0).contains(card)) {
            return;
        }
        selectedCards.clear();
        PlayResult result;
        try {
            result = demoGame.playCard(0, card);
        } catch (IllegalArgumentException | IllegalStateException exception) {
            demoStatus = exception.getMessage();
            updateControls();
            drawTable();
            return;
        }
        hiddenTableCards.add(tableCardKey(0, card));
        Point from = handPosition(0, handIndex);
        Point to = tableCardPosition(demoGame.trickCards().size() - 1);
        demoStatus = "You played " + card + ".";
        animateFlights(List.of(new Flight(card, from.x(), from.y(), to.x(), to.y())), () -> {
            hiddenTableCards.remove(tableCardKey(0, card));
            drawTable();
            if (result.trickComplete()) {
                collectDemoTrick();
            } else {
                runDemoAiTurns();
            }
        });
        updateControls();
        drawTable();
    }

    private void collectDemoTrick() {
        List<PlayedCard> cards = demoGame.trickCards();
        List<Flight> flights = new ArrayList<>();
        for (int index = 0; index < cards.size(); index++) {
            PlayedCard card = cards.get(index);
            hiddenTableCards.add(tableCardKey(card.seat(), card.card()));
            collectingTableCards.add(tableCardKey(card.seat(), card.card()));
            Point from = tableCardPosition(index);
            Point to = seatAnchor(demoGame.lastWinner());
            flights.add(new Flight(card.card(), from.x(), from.y(), to.x(), to.y()));
        }
        demoStatus = seatNames[demoGame.lastWinner()] + " wins the trick.";
        animateFlights(flights, () -> {
            for (PlayedCard card : cards) {
                hiddenTableCards.remove(tableCardKey(card.seat(), card.card()));
                collectingTableCards.remove(tableCardKey(card.seat(), card.card()));
            }
            demoGame.finishTrick();
            drawTable();
            if (demoGame.phase() == HeartsGame.Phase.ROUND_OVER
                    || demoGame.phase() == HeartsGame.Phase.GAME_OVER) {
                demoStatus = demoGame.phase() == HeartsGame.Phase.GAME_OVER
                    ? "Game over - lowest score wins."
                    : "Round " + demoGame.round() + " complete. New round starting...";
                updateControls();
                drawTable();
                if (demoGame.phase() == HeartsGame.Phase.ROUND_OVER) {
                    pauseBeforeNextRound();
                }
            } else {
                runDemoAiTurns();
            }
        });
    }

    private void pauseBeforeNextRound() {
        PauseTransition pause = new PauseTransition(Duration.seconds(1.5));
        activeAnimations.add(pause);
        pause.setOnFinished(event -> {
            activeAnimations.remove(pause);
            if (disposed || demoGame == null || demoGame.phase() != HeartsGame.Phase.ROUND_OVER) {
                return;
            }
            demoGame.startNextRound();
            selectedCards.clear();
            demoStatus = demoGame.phase() == HeartsGame.Phase.PASSING
                ? "Round " + demoGame.round() + " - choose three cards to pass "
                    + demoGame.passDirection() + "."
                : "Round " + demoGame.round() + " - your turn.";
            updateControls();
            drawTable();
            runDemoAiTurns();
        });
        pause.play();
    }

    private void passLiveCards(List<String> cards) {
        long sequence = ++actionSequence;
        requestPending = true;
        updateControls();
        liveStatus = "Sending your three selected cards...";
        drawTable();
        RequestManager.requestPassCards(cards, response -> runOnUiThread(() -> {
            if (disposed || sequence != actionSequence) {
                return;
            }
            requestPending = false;
            if (!responseSucceeded(response)) {
                liveStatus = responseError(response, "Could not pass cards.");
                updateControls();
                drawTable();
                return;
            }
            livePassed = true;
            int target = targetSeat(localSeat, livePassDirection);
            List<Flight> flights = new ArrayList<>();
            for (String card : cards) {
                int index = liveHand.indexOf(card);
                Point from = handPosition(localSeat, index);
                Point to = seatAnchor(target);
                flights.add(new Flight(card, from.x(), from.y(), to.x(), to.y()));
            }
            hiddenHandCards.addAll(cards);
            liveStatus = "Cards chosen; waiting for the other players.";
            animateFlights(flights, () -> {
                hiddenHandCards.clear();
                selectedCards.clear();
                drawTable();
            });
            updateControls();
            drawTable();
        }));
    }

    private void playLiveCard(String card) {
        if (!liveMyTurn || !liveLegalCards.contains(card) || !liveHand.contains(card)) {
            return;
        }
        pendingPlayCard = card;
        pendingPlayHandIndex = liveHand.indexOf(card);
        long sequence = ++actionSequence;
        requestPending = true;
        updateControls();
        liveStatus = "Playing " + card + "...";
        drawTable();
        RequestManager.requestPlayCard(card, response -> runOnUiThread(() -> {
            if (disposed || sequence != actionSequence) {
                return;
            }
            requestPending = false;
            if (!responseSucceeded(response)) {
                pendingPlayCard = null;
                pendingPlayHandIndex = -1;
                liveStatus = responseError(response, "Could not play card.");
                updateControls();
                drawTable();
                return;
            }
            if (response.has("hand") && response.get("hand").isJsonArray()) {
                liveHand = strings(response.getAsJsonArray("hand"));
            } else {
                liveHand.remove(card);
            }
            selectedCards.clear();
            liveMyTurn = false;
            liveStatus = "Card played; waiting for the table update.";
            updateControls();
            drawTable();
        }));
    }

    private void handleGameEvent(JsonObject event) {
        if (player != null && event.has("lobbyId")
                && event.get("lobbyId").getAsInt() != player.getLobbyId()) {
            return;
        }
        runOnUiThread(() -> {
            if (!disposed) {
                liveGameEvents.addLast(event);
                processNextLiveEvent();
            }
        });
    }

    private void processNextLiveEvent() {
        if (disposed || processingLiveEvent || activeFlightBatches > 0 || liveGameEvents.isEmpty()) {
            return;
        }
        processingLiveEvent = true;
        applyGameEvent(liveGameEvents.removeFirst(), () -> {
            processingLiveEvent = false;
            updateControls();
            drawTable();
            processNextLiveEvent();
        });
    }

    private void applyGameEvent(JsonObject event, Runnable onFinished) {
        String command = event.get("command").getAsString();
        switch (command) {
            case "game_started" -> handleGameStarted(event);
            case "round_started" -> handleRoundStarted(event);
            case "player_passed" -> {
                String username = event.has("username") ? event.get("username").getAsString() : "A player";
                liveStatus = username + " passed cards.";
                drawTable();
            }
            case "play_again_vote" -> handlePlayAgainVote(event);
            case "player_disconnected" -> handlePlayerDisconnected(event);
            case "player_reconnected" -> handlePlayerReconnected(event);
            case "cards_received" -> {
                handleCardsReceived(event, onFinished);
                return;
            }
            case "player_turn" -> handlePlayerTurn(event);
            case "card_played" -> {
                handleCardPlayed(event, onFinished);
                return;
            }
            case "trick_won" -> {
                handleTrickWon(event, onFinished);
                return;
            }
            case "round_ended" -> handleRoundEnded(event);
            case "game_ended" -> handleGameEnded(event);
            case "host_left", "game_stopped" -> {
                String message = event.has("message")
                    ? event.get("message").getAsString()
                    : "The game has ended.";
                finishLiveGame(message);
                return;
            }
            default -> {
                onFinished.run();
                return;
            }
        }
        onFinished.run();
    }

    private void handleGameStarted(JsonObject event) {
        actionSequence++;
        requestPending = false;
        liveGameOver = false;
        liveVoteSent = false;
        livePaused = false;
        livePassing = false;
        livePassed = false;
        liveMyTurn = false;
        liveCurrentSeat = -1;
        liveRound = 1;
        liveTrick = 1;
        liveVotes = List.of();
        liveVotesNeeded = 4;
        disconnectedPlayers.clear();
        liveTrickCards.clear();
        liveHand.clear();
        liveLegalCards = List.of();
        selectedCards.clear();
        hiddenHandCards.clear();
        hiddenTableCards.clear();
        collectingTableCards.clear();
        java.util.Arrays.fill(liveRoundPoints, 0);
        java.util.Arrays.fill(livePlaces, 0);
        if (event.has("players") && event.get("players").isJsonArray()) {
            seatNames = strings(event.getAsJsonArray("players")).toArray(String[]::new);
        }
        if (event.has("scores") && event.get("scores").isJsonArray()) {
            copyScores(event.getAsJsonArray("scores"), liveScores);
        } else {
            java.util.Arrays.fill(liveScores, 0);
        }
        tableTitle.setText("Hearts Table");
        liveStatus = "A new game is starting.";
    }

    private void handlePlayAgainVote(JsonObject event) {
        if (event.has("votes") && event.get("votes").isJsonArray()) {
            liveVotes = strings(event.getAsJsonArray("votes"));
        }
        if (event.has("needed")) {
            liveVotesNeeded = event.get("needed").getAsInt();
        }
        if (player != null && event.has("username")
                && player.getUsername().equals(event.get("username").getAsString())) {
            liveVoteSent = true;
        }
        liveStatus = "Play-again votes: " + liveVotes.size() + "/" + liveVotesNeeded + ".";
    }

    private void handlePlayerDisconnected(JsonObject event) {
        String username = event.get("username").getAsString();
        disconnectedPlayers.add(username);
        livePaused = true;
        liveStatus = event.has("message")
            ? event.get("message").getAsString()
            : username + " disconnected. The game is paused.";
    }

    private void handlePlayerReconnected(JsonObject event) {
        String username = event.get("username").getAsString();
        disconnectedPlayers.remove(username);
        livePaused = !disconnectedPlayers.isEmpty();
        liveStatus = livePaused
            ? username + " reconnected. Waiting for the other players."
            : username + " reconnected. Play is resuming.";
    }

    private void handleRoundStarted(JsonObject event) {
        actionSequence++;
        requestPending = false;
        liveRound = event.get("round").getAsInt();
        livePassDirection = event.get("passDirection").getAsString();
        livePassing = !livePassDirection.equals("hold");
        livePassed = false;
        liveMyTurn = false;
        liveCurrentSeat = -1;
        liveTrick = 1;
        liveHeartsBroken = false;
        liveHand = strings(event.getAsJsonArray("hand"));
        liveTrickCards.clear();
        liveLegalCards = List.of();
        java.util.Arrays.fill(liveRoundPoints, 0);
        selectedCards.clear();
        hiddenHandCards.clear();
        hiddenTableCards.clear();
        collectingTableCards.clear();
        liveStatus = livePassing
            ? "Choose three cards to pass " + livePassDirection + "."
            : "Hold round - waiting for the first turn.";
    }

    private void handleCardsReceived(JsonObject event, Runnable onFinished) {
        actionSequence++;
        requestPending = false;
        List<String> nextHand = strings(event.getAsJsonArray("hand"));
        List<String> received = strings(event.getAsJsonArray("cards"));
        int sourceSeat = event.has("from") ? seatForUsername(event.get("from").getAsString()) : -1;
        if (sourceSeat < 0) {
            liveStatus = "The server named an unknown player as the card source.";
            liveHand = nextHand;
            livePassing = false;
            livePassed = false;
            selectedCards.clear();
            onFinished.run();
            return;
        }
        Point from = seatAnchor(sourceSeat);
        List<Flight> flights = new ArrayList<>();
        for (String card : received) {
            int targetIndex = nextHand.indexOf(card);
            Point target = handPosition(localSeat, targetIndex);
            flights.add(new Flight(card, from.x(), from.y(), target.x(), target.y()));
        }
        liveStatus = "Three cards received.";
        liveHand = nextHand;
        hiddenHandCards.addAll(received);
        animateFlights(flights, () -> {
            hiddenHandCards.removeAll(received);
            livePassing = false;
            livePassed = false;
            selectedCards.clear();
            updateControls();
            drawTable();
            onFinished.run();
        });
    }

    private void handlePlayerTurn(JsonObject event) {
        liveCurrentSeat = event.has("playerNum")
            ? event.get("playerNum").getAsInt() - 1
            : seatForUsername(event.get("username").getAsString());
        liveTrick = event.get("trick").getAsInt();
        liveMyTurn = player != null && player.getUsername().equals(event.get("username").getAsString());
        if (liveMyTurn) {
            pendingPlayCard = null;
            pendingPlayHandIndex = -1;
        }
        liveLegalCards = liveMyTurn && event.has("legalCards")
            ? strings(event.getAsJsonArray("legalCards"))
            : List.of();
        selectedCards.clear();
        liveStatus = liveMyTurn
            ? liveLegalCards.isEmpty() ? "Your turn - waiting for legal cards." : "Your turn - play a legal card."
            : event.get("username").getAsString() + " is playing.";
    }

    private void handleCardPlayed(JsonObject event, Runnable onFinished) {
        List<PlayedCard> nextTrick = new ArrayList<>();
        if (event.has("cardsOnTable") && event.get("cardsOnTable").isJsonArray()) {
            for (JsonElement element : event.getAsJsonArray("cardsOnTable")) {
                JsonObject item = element.getAsJsonObject();
                int seat = item.has("playerNum")
                    ? item.get("playerNum").getAsInt() - 1
                    : seatForUsername(item.get("username").getAsString());
                nextTrick.add(new PlayedCard(seat, item.get("card").getAsString()));
            }
        }
        if (nextTrick.isEmpty() && event.has("card")) {
            int seat = event.has("playerNum")
                ? event.get("playerNum").getAsInt() - 1
                : seatForUsername(event.get("username").getAsString());
            nextTrick.add(new PlayedCard(seat, event.get("card").getAsString()));
        }
        if (nextTrick.isEmpty()) {
            liveStatus = "The server sent an empty card-play update.";
            onFinished.run();
            return;
        }

        PlayedCard played = nextTrick.get(nextTrick.size() - 1);
        if (nextTrick.stream().anyMatch(card -> card.seat() < 0 || card.seat() > 3)) {
            liveStatus = "The server sent a card for an unknown seat.";
            onFinished.run();
            return;
        }
        int handIndex = played.seat() == localSeat ? liveHand.indexOf(played.card()) : -1;
        if (played.seat() == localSeat) {
            if (handIndex < 0 && played.card().equals(pendingPlayCard)) {
                handIndex = pendingPlayHandIndex;
            }
            pendingPlayCard = null;
            pendingPlayHandIndex = -1;
            actionSequence++;
            requestPending = false;
            liveHand.remove(played.card());
            selectedCards.clear();
            liveMyTurn = false;
            liveLegalCards = List.of();
        }
        liveTrickCards = nextTrick;
        liveTrick = event.has("trick") ? event.get("trick").getAsInt() : liveTrick;
        liveHeartsBroken = event.has("heartsBroken")
            ? event.get("heartsBroken").getAsBoolean() : liveHeartsBroken;
        hiddenTableCards.add(tableCardKey(played.seat(), played.card()));
        Point from = handPosition(played.seat(), handIndex);
        Point to = tableCardPosition(nextTrick.size() - 1);
        liveStatus = seatNames[played.seat()] + " played " + played.card() + ".";
        animateFlights(List.of(new Flight(played.card(), from.x(), from.y(), to.x(), to.y())), () -> {
            String key = tableCardKey(played.seat(), played.card());
            if (!collectingTableCards.contains(key)) {
                hiddenTableCards.remove(key);
            }
            drawTable();
            onFinished.run();
        });
    }

    private void handleTrickWon(JsonObject event, Runnable onFinished) {
        int winner = event.get("playerNum").getAsInt() - 1;
        if (winner < 0 || winner > 3) {
            liveStatus = "The server sent an unknown trick winner.";
            onFinished.run();
            return;
        }
        if (event.has("points")) {
            liveRoundPoints[winner] += event.get("points").getAsInt();
        }
        List<PlayedCard> cards = List.copyOf(liveTrickCards);
        List<Flight> flights = new ArrayList<>();
        for (int index = 0; index < cards.size(); index++) {
            PlayedCard card = cards.get(index);
            hiddenTableCards.add(tableCardKey(card.seat(), card.card()));
            collectingTableCards.add(tableCardKey(card.seat(), card.card()));
            Point from = tableCardPosition(index);
            Point to = seatAnchor(winner);
            flights.add(new Flight(card.card(), from.x(), from.y(), to.x(), to.y()));
        }
        liveStatus = seatNames[winner] + " won the trick.";
        animateFlights(flights, () -> {
            for (PlayedCard card : cards) {
                hiddenTableCards.remove(tableCardKey(card.seat(), card.card()));
                collectingTableCards.remove(tableCardKey(card.seat(), card.card()));
            }
            if (liveTrickCards.equals(cards)) {
                liveTrickCards.clear();
            }
            drawTable();
            onFinished.run();
        });
    }

    private void handleRoundEnded(JsonObject event) {
        liveCurrentSeat = -1;
        if (event.has("scores")) {
            copyScores(event.getAsJsonArray("scores"), liveScores);
        }
        if (event.has("roundPoints")) {
            copyScores(event.getAsJsonArray("roundPoints"), liveRoundPoints);
        }
        liveStatus = "Round " + event.get("round").getAsInt() + " complete.";
        if (event.has("shotTheMoon") && !event.get("shotTheMoon").getAsString().isBlank()) {
            liveStatus += " " + event.get("shotTheMoon").getAsString() + " shot the moon.";
        }
        liveMyTurn = false;
        liveLegalCards = List.of();
        selectedCards.clear();
    }

    private void handleGameEnded(JsonObject event) {
        actionSequence++;
        requestPending = false;
        liveGameOver = true;
        liveVoteSent = false;
        liveCurrentSeat = -1;
        livePaused = false;
        livePassing = false;
        if (event.has("scores")) {
            copyScores(event.getAsJsonArray("scores"), liveScores);
        }
        if (event.has("places")) {
            copyScores(event.getAsJsonArray("places"), livePlaces);
        }
        if (event.has("players") && event.get("players").isJsonArray()) {
            seatNames = strings(event.getAsJsonArray("players")).toArray(String[]::new);
        }
        liveVotes = List.of();
        liveVotesNeeded = 4;
        liveMyTurn = false;
        livePassing = false;
        selectedCards.clear();
        liveLegalCards = List.of();
        tableTitle.setText("Final Hearts Results");
        liveStatus = event.has("message") ? event.get("message").getAsString() : "Game over.";
        if (event.has("winners") && event.get("winners").isJsonArray()) {
            liveStatus += " Winner: " + String.join(", ", strings(event.getAsJsonArray("winners")));
        }
        if (event.has("rounds")) {
            liveStatus += " Rounds played: " + event.get("rounds").getAsInt() + ".";
        }
        if (event.has("saved") && event.get("saved").isJsonPrimitive()
                && event.getAsJsonPrimitive("saved").isBoolean()
                && !event.get("saved").getAsBoolean()) {
            liveStatus += " Match results were not saved.";
        }
    }

    private void animateFlights(List<Flight> flights, Runnable onFinished) {
        if (disposed || flights.isEmpty()) {
            onFinished.run();
            return;
        }
        DoubleProperty progress = new SimpleDoubleProperty(0);
        AnimationBatch batch = new AnimationBatch(List.copyOf(flights), progress);
        animationBatches.add(batch);
        activeFlightBatches++;
        progress.addListener((observable, oldValue, newValue) -> drawTable());

        Timeline timeline = new Timeline(
            new KeyFrame(Duration.ZERO, new KeyValue(progress, 0)),
            new KeyFrame(Duration.millis(ANIMATION_MILLIS),
                new KeyValue(progress, 1, Interpolator.EASE_BOTH)));
        activeAnimations.add(timeline);
        timeline.setOnFinished(event -> {
            activeAnimations.remove(timeline);
            animationBatches.remove(batch);
            activeFlightBatches--;
            drawTable();
            onFinished.run();
            processNextLiveEvent();
        });
        timeline.play();
        drawTable();
    }

    private void updateControls() {
        if (passButton == null || playButton == null || playAgainButton == null
                || leaveGameButton == null || disbandButton == null) {
            return;
        }
        boolean passing = isPassing();
        passButton.setVisible(passing);
        passButton.setManaged(passing);
        passButton.setDisable(requestPending || activeFlightBatches > 0 || livePaused
            || selectedCards.size() != 3 || (liveGame && livePassed));

        boolean playing = liveGame
            ? !liveGameOver && !livePassing && liveCurrentSeat >= 0
            : demoGame != null && demoGame.phase() == HeartsGame.Phase.PLAYING;
        playButton.setVisible(playing);
        playButton.setManaged(playing);
        boolean canPlay = liveGame
            ? !livePaused && liveMyTurn && selectedCards.size() == 1
                && liveLegalCards.contains(selectedCards.isEmpty() ? "" : selectedCards.iterator().next())
            : demoGame != null && demoGame.phase() == HeartsGame.Phase.PLAYING
                && demoGame.currentSeat() == 0 && selectedCards.size() == 1
                && demoGame.legalCards(0).contains(selectedCards.iterator().next());
        playButton.setDisable(requestPending || activeFlightBatches > 0 || !canPlay);

        boolean showPostGameActions = liveGame && liveGameOver;
        playAgainButton.setVisible(showPostGameActions);
        playAgainButton.setManaged(showPostGameActions);
        playAgainButton.setDisable(requestPending || liveVoteSent);
        leaveGameButton.setVisible(liveGame);
        leaveGameButton.setManaged(liveGame);
        leaveGameButton.setDisable(requestPending);
        boolean canDisband = liveGame && livePaused && player != null && player.isHost();
        disbandButton.setVisible(canDisband);
        disbandButton.setManaged(canDisband);
        disbandButton.setDisable(requestPending);
    }

    private void drawTable() {
        if (gameTableCanvas == null) {
            return;
        }
        GraphicsContext graphics = gameTableCanvas.getGraphicsContext2D();
        graphics.setFill(Color.web("#16352c"));
        graphics.fillRect(0, 0, gameTableCanvas.getWidth(), gameTableCanvas.getHeight());
        graphics.setFill(Color.web("#236b49"));
        graphics.fillOval(85, 43, 590, 244);
        graphics.setStroke(Color.web("#d3ae62"));
        graphics.setLineWidth(3);
        graphics.strokeOval(85, 43, 590, 244);

        List<String> hand = currentHand();
        List<PlayedCard> trickCards = currentTrick();
        int round = liveGame ? liveRound : demoGame == null ? 1 : demoGame.round();
        int trick = liveGame ? liveTrick : demoGame == null ? 1 : demoGame.trick();
        String direction = liveGame ? livePassDirection
            : demoGame == null ? "left" : demoGame.passDirection();
        boolean broken = liveGame ? liveHeartsBroken : demoGame != null && demoGame.heartsBroken();
        String tableCaption = liveGameOver ? "FINAL RESULTS"
            : livePaused ? "GAME PAUSED" : "ROUND " + round + " | " + direction.toUpperCase() + " PASS";
        drawCaption(graphics, tableCaption, 380, 18, 12, Color.web("#f4d98a"));

        drawSeats(graphics);
        drawOpponentCardBacks(graphics, hand.size());
        drawCaption(graphics, "TRICK " + trick + (broken ? " | HEARTS BROKEN" : " | HEARTS NOT BROKEN"),
            380, 99, 12, Color.WHITE);
        for (int index = 0; index < trickCards.size(); index++) {
            PlayedCard card = trickCards.get(index);
            if (!hiddenTableCards.contains(tableCardKey(card.seat(), card.card()))) {
                Point position = tableCardPosition(index);
                drawFaceCard(graphics, card.card(), position.x(), position.y());
            }
        }

        drawCaption(graphics, "YOUR HAND - SELECT CARDS TO PASS OR PLAY", 380, 294, 11,
            Color.web("#f4d98a"));
        List<String> legal = currentLegalCards();
        for (int index = 0; index < hand.size(); index++) {
            String card = hand.get(index);
            if (hiddenHandCards.contains(card)) {
                continue;
            }
            double y = HAND_Y;
            if (selectedCards.contains(card)) {
                y -= 9;
            } else if (index == hoveredCard) {
                y -= 5;
            }
            double x = HAND_X + index * HAND_STEP;
            if (!isPassing() && !legal.isEmpty() && !legal.contains(card)) {
                graphics.setGlobalAlpha(0.42);
            } else if (!isPassing() && !liveGame && demoGame != null
                    && (demoGame.currentSeat() != 0 || demoGame.phase() != HeartsGame.Phase.PLAYING)) {
                graphics.setGlobalAlpha(0.42);
            } else if (!isPassing() && liveGame && !liveMyTurn) {
                graphics.setGlobalAlpha(0.42);
            }
            graphics.drawImage(CardImages.imageFor(card, CARD_WIDTH), x, y);
            graphics.setGlobalAlpha(1);
            if (selectedCards.contains(card)) {
                graphics.setStroke(Color.web("#f4d98a"));
                graphics.setLineWidth(2);
                graphics.strokeRoundRect(x - 2, y - 2, CARD_WIDTH + 4, CARD_HEIGHT + 4, 6, 6);
            }
        }

        for (AnimationBatch batch : animationBatches) {
            double progress = batch.progress().get();
            double eased = progress * progress * (3 - 2 * progress);
            for (Flight flight : batch.flights()) {
                double x = flight.fromX() + (flight.toX() - flight.fromX()) * eased;
                double y = flight.fromY() + (flight.toY() - flight.fromY()) * eased;
                drawFaceCard(graphics, flight.card(), x, y);
            }
        }
        String status = liveGame ? liveStatus : demoStatus;
        drawCaption(graphics, status, 380, 375, 10, Color.web("#c8d6cf"));
        updateControls();
    }

    private void drawSeats(GraphicsContext graphics) {
        for (int seat = 0; seat < 4; seat++) {
            int offset = (seat - localSeat + 4) % 4;
            String score = liveGameOver
                ? "Place " + livePlaces[seat] + " | " + liveScores[seat] + " pts"
                : liveGame
                    ? liveScores[seat] + " pts (+" + liveRoundPoints[seat] + ")"
                    : demoGame == null ? "0 pts" : demoGame.scores().get(seat)
                        + " pts (+" + demoGame.roundPoints().get(seat) + ")";
            if (offset == 0) {
                drawCaption(graphics, seatNames[seat] + " | " + score, 380, 282, 10,
                    Color.web("#f4d98a"));
            } else {
                Point position = switch (offset) {
                    case 1 -> new Point(18, 139);
                    case 2 -> new Point(313, 28);
                    default -> new Point(610, 139);
                };
                drawSeat(graphics, seatNames[seat], score, position.x(), position.y());
            }
        }
    }

    private void drawOpponentCardBacks(GraphicsContext graphics, int localHandSize) {
        int visibleBacks = localHandSize == 0 ? 0 : Math.min(3, localHandSize);
        for (int seat = 0; seat < 4; seat++) {
            int offset = (seat - localSeat + 4) % 4;
            if (offset == 0) {
                continue;
            }
            for (int card = 0; card < visibleBacks; card++) {
                double x;
                double y;
                if (offset == 1) {
                    x = 145 + card * 9;
                    y = 164;
                } else if (offset == 2) {
                    x = 355 + card * 9;
                    y = 67;
                } else {
                    x = 576 + card * 9;
                    y = 164;
                }
                drawCardBack(graphics, x, y, 24, 34);
            }
        }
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
        graphics.drawImage(CardImages.imageFor(card, TABLE_CARD_WIDTH), x, y);
    }

    private void drawCaption(GraphicsContext graphics, String text, double centerX,
                             double baselineY, double fontSize, Color color) {
        graphics.setFont(Font.font("System", fontSize));
        graphics.setFill(color);
        graphics.setTextAlign(TextAlignment.CENTER);
        graphics.fillText(text, centerX, baselineY);
    }

    private List<String> currentHand() {
        if (liveGame) {
            return liveHand;
        }
        return demoGame == null ? List.of() : demoGame.hand(0);
    }

    private List<PlayedCard> currentTrick() {
        return liveGame || demoGame == null ? liveTrickCards : demoGame.trickCards();
    }

    private List<String> currentLegalCards() {
        if (liveGame) {
            return liveLegalCards;
        }
        return demoGame == null ? List.of() : demoGame.legalCards(0);
    }

    private Point handPosition(int seat, int handIndex) {
        if (seat == localSeat) {
            int index = Math.max(0, handIndex);
            return new Point(HAND_X + index * HAND_STEP, HAND_Y);
        }
        return seatAnchor(seat);
    }

    private Point seatAnchor(int seat) {
        int offset = (seat - localSeat + 4) % 4;
        return switch (offset) {
            case 0 -> new Point(380, 280);
            case 1 -> new Point(155, 175);
            case 2 -> new Point(380, 65);
            default -> new Point(605, 175);
        };
    }

    private Point tableCardPosition(int index) {
        return switch (index % 4) {
            case 0 -> new Point(357, 108);
            case 1 -> new Point(404, 157);
            case 2 -> new Point(357, 196);
            default -> new Point(310, 157);
        };
    }

    private int targetSeat(int seat, String direction) {
        return switch (direction) {
            case "left" -> (seat + 1) % 4;
            case "right" -> (seat + 3) % 4;
            case "across" -> (seat + 2) % 4;
            default -> seat;
        };
    }

    private int seatForUsername(String username) {
        for (int seat = 0; seat < seatNames.length; seat++) {
            if (seatNames[seat].equals(username)) {
                return seat;
            }
        }
        return -1;
    }

    private static String tableCardKey(int seat, String card) {
        return seat + ":" + card;
    }

    private static List<String> strings(JsonArray array) {
        List<String> values = new ArrayList<>(array.size());
        for (JsonElement element : array) {
            values.add(element.getAsString());
        }
        return values;
    }

    private static void copyScores(JsonArray array, int[] destination) {
        for (int index = 0; index < Math.min(array.size(), destination.length); index++) {
            destination[index] = array.get(index).getAsInt();
        }
    }

    private record Point(double x, double y) {
    }

    private record Flight(String card, double fromX, double fromY, double toX, double toY) {
    }

    private record AnimationBatch(List<Flight> flights, DoubleProperty progress) {
    }
}
