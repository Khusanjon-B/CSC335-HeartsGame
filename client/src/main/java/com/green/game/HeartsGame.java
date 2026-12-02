package com.green.game;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

public final class HeartsGame {
    public enum Phase {
        PASSING, PLAYING, TRICK_COMPLETE, ROUND_OVER, GAME_OVER
    }

    public record PlayedCard(int seat, String card) {
    }

    public record PassPlan(List<List<String>> outgoing, List<List<String>> incoming) {
        public PassPlan {
            outgoing = outgoing.stream().map(List::copyOf).toList();
            incoming = incoming.stream().map(List::copyOf).toList();
        }

        public List<String> cardsReceivedBy(int seat) {
            return incoming.get(seat);
        }
    }

    public record PlayResult(PlayedCard playedCard, boolean trickComplete, int winner, int points) {
    }

    private static final String[] SUITS = {"C", "D", "S", "H"};
    private static final String[] RANKS = {
        "2", "3", "4", "5", "6", "7", "8", "9", "10", "J", "Q", "K", "A"
    };

    private final Random random;
    private final List<List<String>> hands = new ArrayList<>(4);
    private final List<PlayedCard> trickCards = new ArrayList<>(4);
    private final List<Integer> scores = new ArrayList<>(List.of(0, 0, 0, 0));
    private final List<Integer> roundPoints = new ArrayList<>(List.of(0, 0, 0, 0));
    private int round = 1;
    private int trick = 1;
    private int currentSeat = -1;
    private int lastWinner = -1;
    private int completedTricks;
    private boolean heartsBroken;
    private Phase phase;

    public HeartsGame() {
        this(new Random());
    }

    public HeartsGame(Random random) {
        this.random = random;
        dealRound();
    }

    public Phase phase() {
        return phase;
    }

    public int round() {
        return round;
    }

    public int trick() {
        return trick;
    }

    public int currentSeat() {
        return currentSeat;
    }

    public int lastWinner() {
        return lastWinner;
    }

    public boolean heartsBroken() {
        return heartsBroken;
    }

    public String passDirection() {
        return switch ((round - 1) % 4) {
            case 0 -> "left";
            case 1 -> "right";
            case 2 -> "across";
            default -> "hold";
        };
    }

    public List<String> hand(int seat) {
        return List.copyOf(hands.get(seat));
    }

    public List<PlayedCard> trickCards() {
        return List.copyOf(trickCards);
    }

    public List<Integer> scores() {
        return List.copyOf(scores);
    }

    public List<Integer> roundPoints() {
        return List.copyOf(roundPoints);
    }

    public boolean gameOver() {
        return phase == Phase.GAME_OVER;
    }

    public List<String> legalCards(int seat) {
        if (phase != Phase.PLAYING || seat != currentSeat) {
            return List.of();
        }

        List<String> hand = hands.get(seat);
        if (trickCards.isEmpty()) {
            if (trick == 1 && hand.contains("2C")) {
                return List.of("2C");
            }
            if (!heartsBroken) {
                List<String> nonHearts = hand.stream()
                    .filter(card -> !suit(card).equals("H"))
                    .toList();
                if (!nonHearts.isEmpty()) {
                    return nonHearts;
                }
            }
            return List.copyOf(hand);
        }

        String ledSuit = suit(trickCards.get(0).card());
        List<String> followingSuit = hand.stream()
            .filter(card -> suit(card).equals(ledSuit))
            .toList();
        if (!followingSuit.isEmpty()) {
            return followingSuit;
        }
        if (trick == 1) {
            List<String> noPoints = hand.stream()
                .filter(card -> !isPointCard(card))
                .toList();
            if (!noPoints.isEmpty()) {
                return noPoints;
            }
        }
        return List.copyOf(hand);
    }

    public PassPlan createPassPlan(List<String> localCards) {
        if (phase != Phase.PASSING) {
            throw new IllegalStateException("Cards can only be passed during the passing phase");
        }
        if (localCards.size() != 3 || localCards.stream().distinct().count() != 3
                || !hands.get(0).containsAll(localCards)) {
            throw new IllegalArgumentException("Select three different cards from your hand");
        }

        List<List<String>> outgoing = new ArrayList<>(4);
        for (int seat = 0; seat < 4; seat++) {
            if (seat == 0) {
                outgoing.add(List.copyOf(localCards));
            } else {
                List<String> choices = new ArrayList<>(hands.get(seat));
                Collections.shuffle(choices, random);
                outgoing.add(List.copyOf(choices.subList(0, 3)));
            }
        }
        List<List<String>> incoming = new ArrayList<>(4);
        for (int seat = 0; seat < 4; seat++) {
            incoming.add(new ArrayList<>());
        }
        for (int seat = 0; seat < 4; seat++) {
            incoming.get(passTarget(seat)).addAll(outgoing.get(seat));
        }
        return new PassPlan(outgoing, incoming);
    }

    public void applyPassPlan(PassPlan plan) {
        if (phase != Phase.PASSING) {
            throw new IllegalStateException("Cards can only be passed during the passing phase");
        }
        for (int seat = 0; seat < 4; seat++) {
            List<String> cards = plan.outgoing().get(seat);
            if (cards.size() != 3 || cards.stream().distinct().count() != 3
                    || !hands.get(seat).containsAll(cards)) {
                throw new IllegalArgumentException("Pass plan no longer matches the hands");
            }
        }

        for (int seat = 0; seat < 4; seat++) {
            hands.get(seat).removeAll(plan.outgoing().get(seat));
        }
        for (int seat = 0; seat < 4; seat++) {
            int target = passTarget(seat);
            hands.get(target).addAll(plan.outgoing().get(seat));
            sortHand(hands.get(target));
        }
        beginPlaying();
    }

    public PlayResult playCard(int seat, String card) {
        if (phase != Phase.PLAYING || seat != currentSeat) {
            throw new IllegalStateException("It is not this player's turn");
        }
        if (!legalCards(seat).contains(card)) {
            throw new IllegalArgumentException("That card is not legal for this turn");
        }

        hands.get(seat).remove(card);
        PlayedCard playedCard = new PlayedCard(seat, card);
        trickCards.add(playedCard);
        if (suit(card).equals("H")) {
            heartsBroken = true;
        }

        if (trickCards.size() < 4) {
            currentSeat = (currentSeat + 1) % 4;
            return new PlayResult(playedCard, false, -1, 0);
        }

        lastWinner = trickWinner();
        int points = trickCards.stream().mapToInt(entry -> points(entry.card())).sum();
        roundPoints.set(lastWinner, roundPoints.get(lastWinner) + points);
        phase = Phase.TRICK_COMPLETE;
        return new PlayResult(playedCard, true, lastWinner, points);
    }

    public void finishTrick() {
        if (phase != Phase.TRICK_COMPLETE) {
            throw new IllegalStateException("There is no completed trick to collect");
        }
        trickCards.clear();
        completedTricks++;
        if (completedTricks == 13) {
            finishRound();
            return;
        }
        trick++;
        currentSeat = lastWinner;
        phase = Phase.PLAYING;
    }

    public void startNextRound() {
        if (phase != Phase.ROUND_OVER) {
            throw new IllegalStateException("The round is not ready to restart");
        }
        round++;
        dealRound();
    }

    private void dealRound() {
        hands.clear();
        for (int seat = 0; seat < 4; seat++) {
            hands.add(new ArrayList<>());
        }
        List<String> deck = new ArrayList<>(52);
        for (String suit : SUITS) {
            for (String rank : RANKS) {
                deck.add(rank + suit);
            }
        }
        Collections.shuffle(deck, random);
        for (int index = 0; index < deck.size(); index++) {
            hands.get(index % 4).add(deck.get(index));
        }
        hands.forEach(HeartsGame::sortHand);
        trickCards.clear();
        trick = 1;
        completedTricks = 0;
        heartsBroken = false;
        lastWinner = -1;
        for (int seat = 0; seat < 4; seat++) {
            roundPoints.set(seat, 0);
        }
        if (passDirection().equals("hold")) {
            beginPlaying();
        } else {
            currentSeat = -1;
            phase = Phase.PASSING;
        }
    }

    private void beginPlaying() {
        for (int seat = 0; seat < 4; seat++) {
            if (hands.get(seat).contains("2C")) {
                currentSeat = seat;
                phase = Phase.PLAYING;
                return;
            }
        }
        throw new IllegalStateException("The dealt hands do not contain the 2 of Clubs");
    }

    private int passTarget(int seat) {
        return switch (passDirection()) {
            case "left" -> (seat + 1) % 4;
            case "right" -> (seat + 3) % 4;
            case "across" -> (seat + 2) % 4;
            default -> seat;
        };
    }

    private int trickWinner() {
        String ledSuit = suit(trickCards.get(0).card());
        PlayedCard winner = trickCards.get(0);
        for (PlayedCard entry : trickCards) {
            if (suit(entry.card()).equals(ledSuit)
                    && rankValue(entry.card()) > rankValue(winner.card())) {
                winner = entry;
            }
        }
        return winner.seat();
    }

    private void finishRound() {
        int moonShooter = -1;
        for (int seat = 0; seat < 4; seat++) {
            if (roundPoints.get(seat) == 26) {
                moonShooter = seat;
                break;
            }
        }
        if (moonShooter >= 0) {
            for (int seat = 0; seat < 4; seat++) {
                roundPoints.set(seat, seat == moonShooter ? 0 : 26);
            }
        }
        for (int seat = 0; seat < 4; seat++) {
            scores.set(seat, scores.get(seat) + roundPoints.get(seat));
        }
        phase = scores.stream().anyMatch(score -> score >= 100) ? Phase.GAME_OVER : Phase.ROUND_OVER;
    }

    private static boolean isPointCard(String card) {
        return suit(card).equals("H") || card.equals("QS");
    }

    private static int points(String card) {
        if (card.equals("QS")) {
            return 13;
        }
        return suit(card).equals("H") ? 1 : 0;
    }

    private static String suit(String card) {
        return card.substring(card.length() - 1);
    }

    private static int rankValue(String card) {
        String rank = card.substring(0, card.length() - 1);
        return switch (rank) {
            case "J" -> 11;
            case "Q" -> 12;
            case "K" -> 13;
            case "A" -> 14;
            default -> Integer.parseInt(rank);
        };
    }

    private static void sortHand(List<String> hand) {
        hand.sort((first, second) -> {
            int firstSuit = List.of(SUITS).indexOf(suit(first));
            int secondSuit = List.of(SUITS).indexOf(suit(second));
            int suitOrder = Integer.compare(firstSuit, secondSuit);
            return suitOrder != 0 ? suitOrder : Integer.compare(rankValue(first), rankValue(second));
        });
    }
}
