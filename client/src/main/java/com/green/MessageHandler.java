package com.green;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.function.Consumer;

public class MessageHandler implements Runnable
{
    private static volatile Consumer<JsonObject> lobbyEventHandler;
    private static volatile Consumer<JsonObject> gameEventHandler;
    private static final Object gameEventLock = new Object();
    private static final ConcurrentLinkedQueue<JsonObject> pendingGameEvents = new ConcurrentLinkedQueue<>();
    private static boolean awaitingGameController;

    public static void setLobbyEventHandler(Consumer<JsonObject> handler)
    {
        lobbyEventHandler = handler;
    }

    public static void setGameEventHandler(Consumer<JsonObject> handler)
    {
        synchronized (gameEventLock)
        {
            gameEventHandler = handler;
            if (handler == null)
            {
                awaitingGameController = false;
                pendingGameEvents.clear();
                return;
            }
            JsonObject event;
            while ((event = pendingGameEvents.poll()) != null)
            {
                handler.accept(event);
            }
            awaitingGameController = false;
        }
    }

    @Override
    public void run()
    {
        while (!Thread.currentThread().isInterrupted())
        {
            try 
            {
            String message = MessageBridge.getInQueue().take();
            handleMessage(message);
            }
            catch (InterruptedException e)
            {
                Thread.currentThread().interrupt();
                break;
            }
        }
    }

    private void handleMessage(String message)
    {
        try 
        {
            JsonObject json = JsonParser.parseString(message).getAsJsonObject();
            String command = json.get("command").getAsString();
            
            if (json.has("requestId"))
            {
                int requestId = json.get("requestId").getAsInt();
                if (requestId > 0)
                {
                    RequestManager.handleResponse(requestId, json);
                    return;
                }
            }
            switch (command)
            {
                case "game_started":
                    synchronized (gameEventLock)
                    {
                        awaitingGameController = gameEventHandler == null;
                    }
                    Consumer<JsonObject> lobbyHandler = lobbyEventHandler;
                    if (lobbyHandler != null)
                    {
                        lobbyHandler.accept(json);
                    }
                    dispatchGameEvent(json);
                    break;
                case "player_joined":
                case "player_left":
                    Consumer<JsonObject> handler = lobbyEventHandler;
                    if (handler != null)
                    {
                        handler.accept(json);
                    }
                    break;
                case "host_left":
                    Consumer<JsonObject> hostLeftLobbyHandler = lobbyEventHandler;
                    if (hostLeftLobbyHandler != null)
                    {
                        hostLeftLobbyHandler.accept(json);
                    }
                    dispatchGameEventIfActive(json);
                    break;

                case "round_started":
                case "player_passed":
                case "cards_received":
                case "player_turn":
                case "card_played":
                case "trick_won":
                case "round_ended":
                case "game_ended":
                case "play_again_vote":
                case "game_stopped":
                case "player_disconnected":
                case "player_reconnected":
                    dispatchGameEvent(json);
                    break;
                
                default:
                    System.out.println("Unknown command: " + command);
                    break;
            }
        } 
        catch (Exception e) 
        {
            System.out.println("Invalid server message: " + e.getMessage());
        }
    }

    private static void dispatchGameEvent(JsonObject event)
    {
        synchronized (gameEventLock)
        {
            Consumer<JsonObject> handler = gameEventHandler;
            if (handler == null)
            {
                if (awaitingGameController)
                {
                    pendingGameEvents.offer(event);
                }
            }
            else
            {
                handler.accept(event);
            }
        }

        private static void dispatchGameEventIfActive(JsonObject event)
        {
            synchronized (gameEventLock)
            {
                Consumer<JsonObject> handler = gameEventHandler;
                if (handler != null)
                {
                    handler.accept(event);
                }
            }
        }
    }
}
