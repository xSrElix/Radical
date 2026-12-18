package com.l2jmega.events;

import java.util.ArrayList;
import java.util.List;

import com.l2jmega.Config;
import com.l2jmega.commons.concurrent.ThreadPool;
import com.l2jmega.commons.random.Rnd;
import com.l2jmega.events.manager.EventTask;
import com.l2jmega.gameserver.model.Announcement;
import com.l2jmega.gameserver.model.World;
import com.l2jmega.gameserver.model.actor.instance.Player;
import com.l2jmega.gameserver.model.holder.RewardHolder;
import com.l2jmega.gameserver.network.serverpackets.CreatureSay;
import com.l2jmega.gameserver.network.serverpackets.ExShowScreenMessage;
import com.l2jmega.gameserver.network.serverpackets.MagicSkillUse;

public class LastHero implements EventTask
{
    public enum EventState
    {
        INACTIVE,
        REGISTERING,
        PREPARING,
        FIGHTING
    }

    private EventState _state = EventState.INACTIVE;
    private final List<Player> _players = new ArrayList<>();
    private String _startTime;
    public static final String EVENT_NAME = "Last Hero";

    private LastHero() {}

    public static LastHero getInstance()
    {
        return SingletonHolder.INSTANCE;
    }

    @Override
    public void run()
    {
        if (_state != EventState.INACTIVE) return;

        startRegistration();
    }

    private void startRegistration()
    {
        _state = EventState.REGISTERING;
        _players.clear();

        if (Config.LASTHERO_ANNOUNCE_JOIN)
            Announcement.AnnounceEvents("Last Hero: Registration opened for " + Config.LASTHERO_JOIN_TIME + " minutes! Type .lhe join");

        sendScreenMessage("Last Hero Registration Open!", 10);

        ThreadPool.schedule(this::teleportPlayers, Config.LASTHERO_JOIN_TIME * 60000L);
    }

    private void teleportPlayers()
    {
        if (_players.size() < Config.LASTHERO_MIN_PLAYERS)
        {
            Announcement.AnnounceEvents("Last Hero canceled: not enough players (" + _players.size() + "/" + Config.LASTHERO_MIN_PLAYERS + ")");
            cleanup();
            return;
        }

        _state = EventState.PREPARING;

        for (Player player : _players)
        {
            if (player == null || !player.isOnline()) continue;

            player.setInLastHero(true);
            player.stopAllEffects();
            player.setCurrentHpMp(player.getMaxHp(), player.getMaxMp());
            player.setCurrentCp(player.getMaxCp());

            int x = Config.LASTHERO_ARENA_X + Rnd.get(-Config.LASTHERO_ARENA_RANDOM_OFFSET, Config.LASTHERO_ARENA_RANDOM_OFFSET);
            int y = Config.LASTHERO_ARENA_Y + Rnd.get(-Config.LASTHERO_ARENA_RANDOM_OFFSET, Config.LASTHERO_ARENA_RANDOM_OFFSET);
            int z = Config.LASTHERO_ARENA_Z;

            player.teleToLocation(x, y, z, 0);
            player.broadcastPacket(new MagicSkillUse(player, player, 2025, 1, 1, 0)); // buff animation
        }

        Announcement.AnnounceEvents("Last Hero: " + _players.size() + " players teleported! Prepare in " + Config.LASTHERO_PREPARE_TIME + " seconds!");
        sendScreenMessage("Prepare yourselves!", Config.LASTHERO_PREPARE_TIME);

        ThreadPool.schedule(this::startFight, Config.LASTHERO_PREPARE_TIME * 1000L);
    }

    private void startFight()
    {
        _state = EventState.FIGHTING;
        Announcement.AnnounceEvents("Last Hero: FIGHT! Last player alive wins!");
        sendScreenMessage(Config.LASTHERO_SCREEN_MESSAGE, 10);

        ThreadPool.schedule(this::checkWinner, Config.LASTHERO_FIGHT_TIME * 60000L);
    }

    public void checkWinner()
    {
        List<Player> alive = new ArrayList<>();
        for (Player p : _players)
            if (p != null && p.isOnline() && !p.isDead() && p.isInsideRadius(Config.LASTHERO_ARENA_X, Config.LASTHERO_ARENA_Y, Config.LASTHERO_ARENA_Z, 2000, true, false))
                alive.add(p);

        if (alive.size() == 1)
        {
            Player winner = alive.get(0);
            rewardWinner(winner);
        }
        else if (alive.isEmpty())
        {
            Announcement.AnnounceEvents("Last Hero: No winner! Event ended without survivor.");
        }
        else
        {
            // tempo acabou, último check
            Player winner = alive.get(0);
            rewardWinner(winner);
        }

        cleanup();
    }

    private void rewardWinner(Player winner)
    {
        Announcement.AnnounceEvents("Last Hero: " + winner.getName() + " is the Last Hero! Congratulations!");
        sendScreenMessage(winner.getName() + " wins Last Hero!", 10);

        for (RewardHolder reward : Config.LASTHERO_REWARDS)
        {
            int count = (reward.getMin() == reward.getMax()) ? reward.getMin() : Rnd.get(reward.getMin(), reward.getMax());
            if (Rnd.get(100) < reward.getRewardChance()) // se usar chance < 100
                winner.addItem("LastHero Reward", reward.getRewardId(), count, winner, true);
        }
    }

    private void cleanup()
    {
        for (Player player : _players)
        {
            if (player != null && player.isOnline())
            {
                player.setInLastHero(false);
                player.teleToLocation(Config.LASTHERO_RETURN_X, Config.LASTHERO_RETURN_Y, Config.LASTHERO_RETURN_Z, 0);
            }
        }
        _players.clear();
        _state = EventState.INACTIVE;
    }

    public boolean isRegistered(Player player)
    {
        return _players.contains(player);
    }

    public void addPlayer(Player player)
    {
        if (_state == EventState.REGISTERING && !_players.contains(player))
            _players.add(player);
    }

    public void removePlayer(Player player)
    {
        _players.remove(player);
    }

    public EventState getState()
    {
        return _state;
    }

    private void sendScreenMessage(String text, int seconds)
    {
        World.getInstance().getPlayers().forEach(p -> p.sendPacket(new ExShowScreenMessage(text, seconds * 1000)));
    }


    @Override
    public String getEventIdentifier() { return EVENT_NAME; }

    @Override
    public String getEventStartTime() { return _startTime; }

    public void setEventStartTime(String time) { _startTime = time; }

    private static class SingletonHolder
    {
        private static final LastHero INSTANCE = new LastHero();
    }
}