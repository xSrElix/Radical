package com.l2jmega.gameserver.instancemanager.bossInstancedEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.Map;
import java.util.concurrent.ScheduledFuture;
import java.util.logging.Logger;

import com.l2jmega.Config;
import com.l2jmega.commons.concurrent.ThreadPool;
import com.l2jmega.commons.random.Rnd;
import com.l2jmega.gameserver.data.NpcTable;
import com.l2jmega.gameserver.data.SpawnTable;
import com.l2jmega.gameserver.handler.VoicedCommandHandler;
import com.l2jmega.gameserver.model.L2Spawn;
import com.l2jmega.gameserver.model.actor.instance.Player;
import com.l2jmega.gameserver.model.actor.template.NpcTemplate;
import com.l2jmega.gameserver.model.location.Location;
import com.l2jmega.gameserver.model.location.SpawnLocation;   // <-- IMPORT CORRETO
import com.l2jmega.gameserver.network.clientpackets.Say2;
import com.l2jmega.gameserver.network.serverpackets.CreatureSay;
import com.l2jmega.gameserver.network.serverpackets.ExShowScreenMessage;

public class BossEvent
{
    private static BossEvent _instance;
    public static BossEvent getInstance()
    {
        if (_instance == null)
            _instance = new BossEvent();
        return _instance;
    }

    public L2Spawn bossSpawn;
    public L2Spawn eventNpc;
    public List<Player> eventPlayers = new CopyOnWriteArrayList<>();
    public Location loc;
    public int bossId, objectId;
    public boolean started = false, aborted = false, bossKilled = false;
    private Player lastAttacker = null;
    public ScheduledFuture<?> despawnBoss = null;
    public ScheduledFuture<?> countDownTask = null;
    public String bossName = "";
    public long startTime;

    private EventState state = EventState.INACTIVE;
    protected static final Logger _log = Logger.getLogger(BossEvent.class.getName());

    public enum EventState
    {
        REGISTRATION, TELEPORTING, WAITING, FIGHTING, FINISHING, INACTIVE
    }

    private BossEvent()
    {
        VoicedCommandHandler.getInstance().registerHandler(new BossEventCMD());
        NextBossEvent.getInstance().startCalculationOfNextEventTime();
        _log.info("Boss Event loaded.");
    }

    /* ---------- GETTERS / SETTERS ---------- */
    public EventState getState() { return state; }
    public void setState(EventState s) { state = s; }
    public void setLastAttacker(Player p) { lastAttacker = p; }
    public int getObjectId() { return objectId; }
    public L2Spawn getBossSpawn() { return bossSpawn; }

    public boolean addPlayer(Player p) { return !eventPlayers.contains(p) && eventPlayers.add(p); }
    public boolean removePlayer(Player p) { return eventPlayers.remove(p); }
    public boolean isRegistered(Player p) { return eventPlayers.contains(p); }

    /* ---------- EVENT FLOW ---------- */
    public void startRegistration()
    {
        if (state != EventState.INACTIVE) return;

        setState(EventState.REGISTRATION);
        bossKilled = false;
        lastAttacker = null;
        eventPlayers.clear();
        spawnNpc();
        announce("Registration opened! Register at the Boss Event NPC! (" + Config.BOSS_EVENT_REGISTRATION_TIME + "s)", true);

        // === AQUI COMEÇA A CONTAGEM OFICIAL (A ÚNICA!) ===
        startCountDown(Config.BOSS_EVENT_REGISTRATION_TIME, true);

        ThreadPool.schedule(this::startTeleport, Config.BOSS_EVENT_REGISTRATION_TIME * 1000L);
    }

    private void spawnNpc()
    {
        try
        {
        	NpcTemplate tmpl = NpcTable.getInstance().getTemplate(Config.BOSS_EVENT_REGISTER_NPC_ID);
            eventNpc = new L2Spawn(tmpl);
            
            // CORREÇÃO: Use SpawnLocation com heading (pode ser 0)
            eventNpc.setLoc(new SpawnLocation(
                Config.BOSS_EVENT_REGISTRATION_NPC_LOCATION.getX(),
                Config.BOSS_EVENT_REGISTRATION_NPC_LOCATION.getY(),
                Config.BOSS_EVENT_REGISTRATION_NPC_LOCATION.getZ(),
                0
            ));

            eventNpc.setRespawnDelay(0);
            SpawnTable.getInstance().addNewSpawn(eventNpc, false);
            eventNpc.doSpawn(false);  // <-- boolean
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    private void despawnNpc(L2Spawn spawn)
    {
        if (spawn != null)
        {
            spawn.setRespawnState(false);
            if (spawn.getNpc() != null)
                spawn.getNpc().deleteMe();
            SpawnTable.getInstance().deleteSpawn(spawn, false);
        }
    }

    private void startTeleport()
    {
        if (eventPlayers.size() < Config.BOSS_EVENT_MIN_PLAYERS)
        {
            announce("Event cancelled: not enough players!", false);
            setState(EventState.INACTIVE);
            despawnNpc(eventNpc);
            eventPlayers.clear();
            return;
        }

        despawnNpc(eventNpc);
        setState(EventState.TELEPORTING);
        announce("Event started! Teleporting in " + Config.BOSS_EVENT_TIME_TO_TELEPORT_PLAYERS + "s", false);
        startCountDown(Config.BOSS_EVENT_TIME_TO_TELEPORT_PLAYERS, true);

        loc = Rnd.get(Config.BOSS_EVENT_LOCATIONS_LIST);
        bossId = Rnd.get(Config.BOSS_EVENT_BOSS_LIST);
        bossName = NpcTable.getInstance().getTemplate(bossId).getName();

        final Location targetLoc = loc;
        ThreadPool.schedule(() ->
        {
            for (Player p : eventPlayers)
            {
                if (p == null || !p.isOnline())
                    continue;
                if (p.isDead())
                    p.doRevive();
                p.teleToLocation(targetLoc, 300);
                p.getAppearance().setVisible();
                p.broadcastUserInfo();
                if (p.isPhantom())
                {
                    if (p.isSpawnProtected())
                        p.setSpawnProtection(false);
                    p.setAttackP(false);
                }
            }
        }, Config.BOSS_EVENT_TIME_TO_TELEPORT_PLAYERS * 1000L);

        ThreadPool.schedule(this::startFight, (Config.BOSS_EVENT_TIME_TO_TELEPORT_PLAYERS + Config.BOSS_EVENT_TIME_TO_WAIT) * 1000L);
    }

    private void startFight()
    {
        setState(EventState.FIGHTING);
        announce("Fight started! Kill " + bossName + "!", false);
        startCountDown(Config.BOSS_EVENT_TIME_TO_DESPAWN_BOSS, false);

        try
        {
            NpcTemplate tmpl = NpcTable.getInstance().getTemplate(bossId);
            bossSpawn = new L2Spawn(tmpl);
            
            // CORREÇÃO: Use SpawnLocation com heading aleatório
            bossSpawn.setLoc(new SpawnLocation(
                loc.getX(),
                loc.getY(),
                loc.getZ(),
                Rnd.get(65536)
            ));

            bossSpawn.setRespawnDelay(0);
            SpawnTable.getInstance().addNewSpawn(bossSpawn, false);
            bossSpawn.doSpawn(false);  // <-- boolean
            objectId = bossSpawn.getNpc().getObjectId();
            
            // Start combat AI for all registered Phantoms inside the BossEvent arena
            final com.l2jmega.gameserver.model.actor.Npc spawnedBoss = bossSpawn.getNpc();
            for (Player p : eventPlayers)
            {
                if (p != null && p.isOnline() && p.isPhantom())
                {
                    if (p.isDead())
                        p.doRevive();
                    if (loc != null && !p.isInsideRadius(loc.getX(), loc.getY(), loc.getZ(), 1200, false, false))
                        p.teleToLocation(loc, 250);
                    p.getAppearance().setVisible();
                    p.broadcastUserInfo();
                    if (p.isSpawnProtected())
                        p.setSpawnProtection(false);
                    p.setAttackP(false);
                    p.setTarget(spawnedBoss);
                    phantom.PhantomCombatEngine.findAndEngage(p, phantom.PhantomCombatEngine.Mode.FARM);
                }
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }

        despawnBoss = ThreadPool.schedule(this::despawnBoss, Config.BOSS_EVENT_TIME_TO_DESPAWN_BOSS * 1000L);
    }

    private void despawnBoss()
    {
        despawnNpc(bossSpawn);
        finishEvent();
    }

    public void finishEvent()
    {
        started = false;

        // === ANÚNCIOS FINAIS LIMPOS (SEM §) ===
        NextBossEvent.announce("Boss Event has ended! Thanks for participating!");

        if (bossKilled)
        {
            NextBossEvent.announce("The boss " + bossName + " has been defeated!");
            
            if (Config.BOSS_EVENT_REWARD_LAST_ATTACKER && lastAttacker != null)
                NextBossEvent.announce("Last Hit: " + lastAttacker.getName());

            if (Config.BOSS_EVENT_REWARD_MAIN_DAMAGE_DEALER)
            {
                Player top = getMainDamageDealer();
                if (top != null && top.getBossEventDamage() > 0)
                    NextBossEvent.announce("Top Damage: " + top.getName() + " (" + top.getBossEventDamage() + " damage)");
            }
        }
        else
        {
            NextBossEvent.announce("The boss escaped! No one was strong enough!");
        }

        // === PRÓXIMO EVENTO ===
        NextBossEvent.announce("Next Boss Event in " + NextBossEvent.getTimeRemaining());

        // === REAGENDAR PRÓXIMO EVENTO AUTOMÁTICO (ESSENCIAL!) ===
        NextBossEvent.getInstance().startCalculationOfNextEventTime();

        // === REWARDS E LIMPEZA ===
        rewardPlayers();
        for (Player p : eventPlayers)
        {
            if (p != null)
                p.setBossEventDamage(0); // Reset dano
        }

        // === ESTADO FINAL ===
        setState(EventState.FINISHING);
        startCountDown(Config.BOSS_EVENT_TIME_TO_TELEPORT_PLAYERS, true);
        if (despawnBoss != null)
            despawnBoss.cancel(true);

        // === TELEPORTE DE VOLTA E DESPAWN ASSÍNCRONO DOS BOTS ===
        ThreadPool.schedule(() ->
        {
            final List<phantom.PhantomOld> toDespawn = new ArrayList<>();
            try
            {
                for (Player p : eventPlayers)
                {
                    if (p != null && p.isOnline())
                    {
                        if (p.isPhantom())
                        {
                            toDespawn.add((phantom.PhantomOld) p);
                        }
                        else
                        {
                            if (p.isDead())
                                p.doRevive();
                            p.teleToLocation(new Location(83374, 148081, -3407), 300);
                        }
                    }
                }
            }
            finally
            {
                eventPlayers.clear();
                bossKilled = false;
                lastAttacker = null;
                setState(EventState.INACTIVE);
            }
            if (!toDespawn.isEmpty())
                despawnBatchAsync(toDespawn, 0);
        }, Config.BOSS_EVENT_TIME_TO_TELEPORT_PLAYERS * 1000L);
    }
    
    private static void despawnBatchAsync(final List<phantom.PhantomOld> phantoms, final int startIndex)
    {
        final int batchSize = 5;
        final int endIndex = Math.min(phantoms.size(), startIndex + batchSize);
        for (int i = startIndex; i < endIndex; i++)
        {
            final phantom.PhantomOld p = phantoms.get(i);
            if (p != null && p.isOnline())
                p.despawnPlayer();
        }
        if (endIndex < phantoms.size())
            ThreadPool.schedule(() -> despawnBatchAsync(phantoms, endIndex), 150L);
    }

    public Player getMainDamageDealer()
    {
        Player top = null;
        int max = 0;
        for (Player p : eventPlayers)
        {
            if (p.getBossEventDamage() > max)
            {
                max = p.getBossEventDamage();
                top = p;
            }
        }
        return top;
    }

    public void rewardPlayers()
    {
        for (Player p : eventPlayers)
        {
            if (p == null || !p.isOnline())
                continue;
            if (p.getBossEventDamage() >= Config.BOSS_EVENT_MIN_DAMAGE_TO_OBTAIN_REWARD)
                reward(p, Config.BOSS_EVENT_GENERAL_REWARDS);
            else
                p.sendMessage("Min damage not reached: " + p.getBossEventDamage() + "/" + Config.BOSS_EVENT_MIN_DAMAGE_TO_OBTAIN_REWARD);
        }

        if (Config.BOSS_EVENT_REWARD_MAIN_DAMAGE_DEALER)
        {
            Player top = getMainDamageDealer();
            if (top != null && top.isOnline() && top.getBossEventDamage() >= Config.BOSS_EVENT_MIN_DAMAGE_TO_OBTAIN_REWARD)
                reward(top, Config.BOSS_EVENT_MAIN_DAMAGE_DEALER_REWARDS);
        }
    }

    public void reward(Player p, Map<Integer, Integer> map)
    {
        for (Map.Entry<Integer, Integer> e : map.entrySet())
            p.addItem("BossEvent", e.getKey(), e.getValue(), null, true);
    }

    public void announce(String msg, boolean screen)
    {
        final CreatureSay cs = new CreatureSay(0, Say2.CRITICAL_ANNOUNCE, "Boss Event", msg);
        for (Player p : com.l2jmega.gameserver.model.World.getInstance().getPlayers())
        {
            if (p != null && p.isOnline())
                p.sendPacket(cs);
        }
        if (screen && Config.BOSS_EVENT_TIME_ON_SCREEN)
        {
            final ExShowScreenMessage sMsg = new ExShowScreenMessage(msg, 5000);
            for (Player p : eventPlayers)
            {
                if (p != null && p.isOnline())
                    p.sendPacket(sMsg);
            }
        }
    }

    public void startCountDown(int timeInSeconds, boolean screen)
    {
        if (countDownTask != null)
            countDownTask.cancel(true);

        final int[] remaining = { timeInSeconds };

        countDownTask = ThreadPool.scheduleAtFixedRate(() ->
        {
            int secs = remaining[0]--;

            if (secs <= 0)
            {
                final ScheduledFuture<?> task = countDownTask;
                if (task != null)
                    task.cancel(true);
                return;
            }

            String msg = null;

            if (secs == timeInSeconds)
            {
                if (secs >= 60)
                {
                    int min = secs / 60;
                    msg = min == 1 ? "Time remaining: 1 minute!" : "Time remaining: " + min + " minutes!";
                }
                else
                    msg = "Time remaining: " + secs + " seconds!";
            }
            else if (secs == 300) msg = "5 minutes until teleport!";
            else if (secs == 180) msg = "3 minutes until teleport!";
            else if (secs == 120) msg = "2 minutes until teleport!";
            else if (secs == 60)  msg = "1 minute until teleport!";
            else if (secs == 30)  msg = "30 seconds until teleport!";
            else if (secs == 10)  msg = "10 seconds until teleport!";
            else if (secs <= 5)   msg = secs + " seconds until teleport!";

            if (msg != null)
                announce(msg, screen);

        }, 1000, 1000);
    }
}