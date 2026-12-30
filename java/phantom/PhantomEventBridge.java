package phantom;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledFuture;
import java.util.logging.Logger;

import com.l2jmega.Config;
import com.l2jmega.commons.concurrent.ThreadPool;
import com.l2jmega.commons.random.Rnd;
import com.l2jmega.events.Arena1x1;
import com.l2jmega.events.Arena2x2;
import com.l2jmega.events.Arena5x5;
import com.l2jmega.events.Arena9x9;
import com.l2jmega.events.ArenaTask;
import com.l2jmega.events.CTF;
import com.l2jmega.events.PartyZoneTask;
import com.l2jmega.events.pvpevent.PvPEvent;
import com.l2jmega.gameserver.data.CharTemplateTable;
import com.l2jmega.gameserver.data.PlayerNameTable;
import com.l2jmega.gameserver.idfactory.IdFactory;
import com.l2jmega.gameserver.instancemanager.bossInstancedEvent.BossEvent;
import com.l2jmega.gameserver.instancemanager.bossInstancedEvent.BossEvent.EventState;
import com.l2jmega.gameserver.model.World;
import com.l2jmega.gameserver.model.actor.appearance.PcAppearance;
import com.l2jmega.gameserver.model.actor.instance.Player;
import com.l2jmega.gameserver.model.actor.template.PlayerTemplate;
import com.l2jmega.gameserver.model.base.Experience;
import com.l2jmega.gameserver.model.base.Sex;
import com.l2jmega.gameserver.model.olympiad.CompetitionType;
import com.l2jmega.gameserver.model.olympiad.Olympiad;
import com.l2jmega.gameserver.model.olympiad.OlympiadManager;
import com.l2jmega.gameserver.network.L2GameClient;
import com.l2jmega.gameserver.network.L2GameClient.GameClientState;

/**
 * Single async scheduler coordinating Phantom participation in Olympiad, CTF, Tournament (Arena),
 * PvPEvent and BossEvent with on-demand spawning and batched async cleanup.
 */
public final class PhantomEventBridge
{
	private static final Logger _log = Logger.getLogger(PhantomEventBridge.class.getName());
	private static final PhantomEventBridge _instance = new PhantomEventBridge();
	
	private final Set<Integer> _olympiadRegistered = ConcurrentHashMap.newKeySet();
	private final Set<Integer> _ctfRegistered = ConcurrentHashMap.newKeySet();
	private final Set<Integer> _bossEventRegistered = ConcurrentHashMap.newKeySet();
	private final Set<Integer> _tournamentSpawned = ConcurrentHashMap.newKeySet();
	private final Set<Integer> _partyZoneSpawned = ConcurrentHashMap.newKeySet();
	private final Set<Integer> _pvpEventSpawned = ConcurrentHashMap.newKeySet();
	private final Set<Integer> _revivingBots = ConcurrentHashMap.newKeySet();
	private final Set<Integer> _onDemandSpawned = ConcurrentHashMap.newKeySet();
	private ScheduledFuture<?> _bridgeTask;
	
	public static PhantomEventBridge getInstance()
	{
		return _instance;
	}
	
	private PhantomEventBridge()
	{
	}
	
	public synchronized void init()
	{
		if (!Config.ENABLE_PHANTOM_OLYMPIAD && !Config.ENABLE_PHANTOM_CTF && !Config.ENABLE_PHANTOM_TOURNAMENT
			&& !Config.ENABLE_PHANTOM_PVPEVENT && !Config.ENABLE_PHANTOM_BOSSEVENT && !Config.ENABLE_PHANTOM_PARTY_ZONE)
			return;
		
		if (_bridgeTask != null && !_bridgeTask.isCancelled())
			return;
		
		final long intervalMs = Math.max(15000L, Config.PHANTOM_OLYMPIAD_REGISTER_INTERVAL * 1000L);
		_bridgeTask = ThreadPool.scheduleAtFixedRate(this::bridgeTick, 20000L, intervalMs);
		if (Config.PHANTOM_CONSOLE_LOGS)
			_log.info("[Phantom][Event] Ponte de eventos iniciada.");
	}
	
	public void onPhantomDespawn(PhantomOld phantom)
	{
		if (phantom == null)
			return;
		final int id = phantom.getObjectId();
		_olympiadRegistered.remove(id);
		_ctfRegistered.remove(id);
		_bossEventRegistered.remove(id);
		_tournamentSpawned.remove(id);
		_partyZoneSpawned.remove(id);
		_pvpEventSpawned.remove(id);
		_revivingBots.remove(id);
		_onDemandSpawned.remove(id);
		
		try
		{
			if (CTF._players != null)
				CTF._players.remove(phantom);
			if (CTF._playersShuffle != null)
				CTF._playersShuffle.remove(phantom);
			if (BossEvent.getInstance() != null)
				BossEvent.getInstance().removePlayer(phantom);
			Arena1x1.getInstance().remove(phantom);
			Arena2x2.getInstance().remove(phantom);
			Arena5x5.getInstance().remove(phantom);
			Arena9x9.getInstance().remove(phantom);
			OlympiadManager.getInstance().unRegisterNoble(phantom);
		}
		catch (Exception ignored)
		{
		}
	}
	
	private void bridgeTick()
	{
		final List<PhantomOld> available = new ArrayList<>(PhantomPartyManager.getInstance().getOnlineRegisteredPhantoms());
		
		if (Config.ENABLE_PHANTOM_OLYMPIAD)
			handleOlympiad(available);
		if (Config.ENABLE_PHANTOM_CTF)
			handleCTF(available);
		if (Config.ENABLE_PHANTOM_BOSSEVENT)
			handleBossEvent(available);
		if (Config.ENABLE_PHANTOM_TOURNAMENT)
			handleTournament(available);
		if (Config.ENABLE_PHANTOM_PARTY_ZONE)
			handlePartyZone();
		if (Config.ENABLE_PHANTOM_PVPEVENT)
			handlePvPEvent();
	}
	
	private void handlePvPEvent()
	{
		if (!PvPEvent.getInstance().isActive())
		{
			if (!_pvpEventSpawned.isEmpty())
				despawnOnDemandSet(_pvpEventSpawned);
			return;
		}
		if (!_pvpEventSpawned.isEmpty())
			return;
		
		final int targetCount = Math.max(Config.PHANTOM_PVPEVENT_MIN_BOTS, Config.PHANTOM_PVPEVENT_MAX_BOTS);
		int x = 82698, y = 148638, z = -3473;
		if (Config.MONSTER_LOCS != null && Config.MONSTER_LOCS_COUNT > 0)
		{
			final int[] loc = Config.MONSTER_LOCS[0];
			x = loc[0]; y = loc[1]; z = loc[2];
		}
		int spawned = 0;
		for (int i = 0; i < targetCount; i++)
		{
			final PhantomOld bot = spawnEventPhantom(x, y, z);
			if (bot == null)
				continue;
			_pvpEventSpawned.add(bot.getObjectId());
			PhantomCombatEngine.findAndEngage(bot, PhantomCombatEngine.Mode.PVP);
			spawned++;
		}
		if (spawned > 0 && Config.PHANTOM_CONSOLE_LOGS)
			_log.info("[Phantom][PvPEvent] " + spawned + " bots enviados para o PvPEvent.");
	}
	
	private void handlePartyZone()
	{
		if (!PartyZoneTask.isStarted())
		{
			if (!_partyZoneSpawned.isEmpty())
				despawnOnDemandSet(_partyZoneSpawned);
			return;
		}
		if (!_partyZoneSpawned.isEmpty())
		{
			// Auto-revive dead PartyZone bots after 4-6s, rebuff and teleport once back to their party/spot
			for (int id : new ArrayList<>(_partyZoneSpawned))
			{
				final Player p = World.getInstance().getPlayer(id);
				if (!(p instanceof PhantomOld) || !p.isOnline() || !p.isDead())
					continue;
				if (!_revivingBots.add(id))
					continue;
				final PhantomOld deadBot = (PhantomOld) p;
				ThreadPool.schedule(() ->
				{
					try
					{
						if (deadBot.isOnline() && deadBot.isDead() && PartyZoneTask.isStarted())
						{
							deadBot.doRevive();
							PhantomClassProfile.applyArchetypeBuffs(deadBot, PhantomClassProfile.getProfile(deadBot.getClassId()).archetype);
							deadBot.heal();
							int rx = deadBot.getX(), ry = deadBot.getY(), rz = deadBot.getZ();
							if (deadBot.getParty() != null && deadBot.getParty().getLeader() != null && deadBot.getParty().getLeader() != deadBot && !deadBot.getParty().getLeader().isDead())
							{
								rx = deadBot.getParty().getLeader().getX();
								ry = deadBot.getParty().getLeader().getY();
								rz = deadBot.getParty().getLeader().getZ();
							}
							else if (Config.MONSTER_LOCS != null && Config.MONSTER_LOCS_COUNT > 0)
							{
								final int[] loc = Config.MONSTER_LOCS[Rnd.get(Config.MONSTER_LOCS_COUNT)];
								rx = loc[0]; ry = loc[1]; rz = loc[2];
							}
							deadBot.teleToLocation(rx + Rnd.get(-100, 100), ry + Rnd.get(-100, 100), rz + 10, 0);
							final PhantomCombatEngine.Mode mode = (Rnd.get(100) < Config.PHANTOM_PARTY_ZONE_PVP_CHANCE) ? PhantomCombatEngine.Mode.PVP : PhantomCombatEngine.Mode.FARM;
							PhantomCombatEngine.findAndEngage(deadBot, mode);
						}
					}
					finally
					{
						_revivingBots.remove(id);
					}
				}, Rnd.get(4000, 6000));
			}
			return;
		}
		
		if (Config.MONSTER_LOCS == null || Config.MONSTER_LOCS_COUNT <= 0)
			return;
		
		final int partiesToSpawn = Math.max(Config.PHANTOM_PARTY_ZONE_MIN_PARTIES, Config.PHANTOM_PARTY_ZONE_MAX_PARTIES);
		final int partySize = Math.max(2, Math.min(9, Config.PHANTOM_PARTY_MAX_SIZE));
		final List<com.l2jmega.gameserver.model.pledge.Clan> phantomClans = PhantomClanManager.getInstance().getPhantomClans();
		int totalSpawned = 0;
		
		for (int pIdx = 0; pIdx < partiesToSpawn; pIdx++)
		{
			final int[] loc = Config.MONSTER_LOCS[pIdx % Config.MONSTER_LOCS_COUNT];
			final com.l2jmega.gameserver.model.pledge.Clan partyClan = !phantomClans.isEmpty() ? phantomClans.get(pIdx % phantomClans.size()) : null;
			final List<PhantomOld> members = new ArrayList<>(partySize);
			for (int m = 0; m < partySize; m++)
			{
				final PhantomOld bot = spawnEventPhantom(loc[0], loc[1], loc[2], partyClan == null);
				if (bot == null)
					continue;
				if (partyClan != null)
					PhantomClanManager.getInstance().assignSpecificClan(bot, partyClan);
				_partyZoneSpawned.add(bot.getObjectId());
				members.add(bot);
				totalSpawned++;
			}
			// Group into a real L2Party (zero friendly fire, shared heals/buffs, coordinated mob assist)
			PhantomPartyManager.getInstance().formPartyFromList(members);
			final PhantomCombatEngine.Mode mode = (Rnd.get(100) < Config.PHANTOM_PARTY_ZONE_PVP_CHANCE) ? PhantomCombatEngine.Mode.PVP : PhantomCombatEngine.Mode.FARM;
			for (PhantomOld bot : members)
				PhantomCombatEngine.findAndEngage(bot, mode);
		}
		
		if (totalSpawned > 0 && Config.PHANTOM_CONSOLE_LOGS)
			_log.info("[Phantom][PartyZone] " + partiesToSpawn + " parties reais (" + totalSpawned + " bots) enviadas ao Party Zone.");
	}
	
	private PhantomOld spawnEventPhantom(int x, int y, int z)
	{
		return spawnEventPhantom(x, y, z, true);
	}
	
	private PhantomOld spawnEventPhantom(int x, int y, int z, boolean autoAssignClan)
	{
		try
		{
			final int objectId = IdFactory.getInstance().getNextId();
			final String accountName = "AutoEvent";
			final String playerName = PhantomNameManager.INSTANCE.getRandomAvailableName();
			final int classId = PhantomClassProfile.getRandomCombatClass().getId();
			final PlayerTemplate template = CharTemplateTable.getInstance().getTemplate(classId);
			final Sex randomSex = Rnd.nextBoolean() ? Sex.MALE : Sex.FEMALE;
			final PcAppearance app = new PcAppearance((byte) Rnd.get(0, 2), (byte) Rnd.get(0, 3), (byte) Rnd.get(0, randomSex == Sex.MALE ? 4 : 6), randomSex);
			
			final PhantomOld phantom = new PhantomOld(objectId, template, accountName, app);
			phantom.setName(playerName);
			phantom.setAccessLevel(Config.DEFAULT_ACCESS_LEVEL);
			PlayerNameTable.getInstance().addPlayer(objectId, accountName, playerName, phantom.getAccessLevel().getLevel());
			phantom.setBaseClass(phantom.getClassId());
			
			final long tXp = Experience.LEVEL[Math.min(81, Experience.MAX_LEVEL)];
			if (phantom.getExp() < tXp)
				phantom.addExpAndSp(tXp - phantom.getExp(), 0);
			
			final L2GameClient client = new L2GameClient(null);
			client.setDetached(true);
			phantom.setClient(client);
			client.setActiveChar(phantom);
			phantom.setOnlineStatus(true, false);
			client.setState(GameClientState.IN_GAME);
			client.setAccountName(accountName);
			World.getInstance().addPlayer(phantom);
			phantom.setIsPhantom(true);
			
			PhantomClassProfile.applyNativeSkills(phantom);
			final PhantomClassProfile.Profile profile = PhantomClassProfile.getProfile(phantom.getClassId());
			PhantomClassProfile.equipClassSet(phantom);
			PhantomClassProfile.applyArchetypeBuffs(phantom, profile.archetype);
			
			phantom.spawnMe(x + Rnd.get(-60, 60), y + Rnd.get(-60, 60), z);
			phantom.onPlayerEnter();
			if (autoAssignClan)
				PhantomClanManager.getInstance().assignClanOnSpawn(phantom);
			PhantomClassProfile.maintainSummonerPet(phantom, profile);
			phantom.heal();
			
			_onDemandSpawned.add(objectId);
			return phantom;
		}
		catch (Exception e)
		{
			_log.warning("[Phantom][Event] Falha ao spawnar bot sob demanda: " + e.getMessage());
			return null;
		}
	}
	
	private void despawnOnDemandSet(Set<Integer> tracked)
	{
		final List<PhantomOld> toDespawn = new ArrayList<>();
		for (int id : new ArrayList<>(tracked))
		{
			tracked.remove(id);
			if (!_onDemandSpawned.contains(id))
				continue;
			final Player p = World.getInstance().getPlayer(id);
			if (p instanceof PhantomOld && p.isOnline())
				toDespawn.add((PhantomOld) p);
		}
		if (!toDespawn.isEmpty())
			despawnBatchAsync(toDespawn, 0);
	}
	
	private static void despawnBatchAsync(final List<PhantomOld> phantoms, final int startIndex)
	{
		final int batchSize = 5;
		final int endIndex = Math.min(phantoms.size(), startIndex + batchSize);
		for (int i = startIndex; i < endIndex; i++)
		{
			final PhantomOld p = phantoms.get(i);
			if (p != null && p.isOnline())
				p.despawnPlayer();
		}
		if (endIndex < phantoms.size())
			ThreadPool.schedule(() -> despawnBatchAsync(phantoms, endIndex), 150L);
	}
	
	private void handleOlympiad(List<PhantomOld> available)
	{
		if (!Olympiad.getInstance().inCompPeriod())
		{
			if (!_olympiadRegistered.isEmpty())
				despawnOnDemandSet(_olympiadRegistered);
			return;
		}
		
		_olympiadRegistered.removeIf(id -> {
			final Player p = World.getInstance().getPlayer(id);
			return p == null || !p.isOnline();
		});
		
		int added = 0;
		for (PhantomOld phantom : available)
		{
			if (_olympiadRegistered.size() >= Config.PHANTOM_OLYMPIAD_MAX_BOTS)
				break;
			if (_olympiadRegistered.contains(phantom.getObjectId()))
				continue;
			if (!phantom.isNoble())
				phantom.setNoble(true, false);
			if (OlympiadManager.getInstance().registerNoble(phantom, CompetitionType.NON_CLASSED))
			{
				_olympiadRegistered.add(phantom.getObjectId());
				added++;
			}
		}
		
		while (_olympiadRegistered.size() < Config.PHANTOM_OLYMPIAD_MAX_BOTS)
		{
			final PhantomOld bot = spawnEventPhantom(82698, 148638, -3473);
			if (bot == null)
				break;
			bot.setNoble(true, false);
			if (OlympiadManager.getInstance().registerNoble(bot, CompetitionType.NON_CLASSED))
			{
				_olympiadRegistered.add(bot.getObjectId());
				added++;
			}
			else
			{
				bot.despawnPlayer();
				break;
			}
		}
		
		if (added > 0 && Config.PHANTOM_CONSOLE_LOGS)
			_log.info("[Phantom][Olympiad] " + added + " bots inscritos (total=" + _olympiadRegistered.size() + ").");
	}
	
	private void handleCTF(List<PhantomOld> available)
	{
		if (!CTF.is_joining())
		{
			if (!CTF.is_started() && !CTF.is_teleport() && !_ctfRegistered.isEmpty())
				despawnOnDemandSet(_ctfRegistered);
			return;
		}
		
		_ctfRegistered.removeIf(id -> {
			final Player p = World.getInstance().getPlayer(id);
			return p == null || !p.isOnline();
		});
		
		final int targetCount = Math.max(Config.PHANTOM_CTF_MIN_BOTS, Math.min(Config.PHANTOM_CTF_MAX_BOTS, Config.PHANTOM_CTF_MAX_BOTS));
		int added = 0;
		for (PhantomOld phantom : available)
		{
			if (_ctfRegistered.size() >= targetCount)
				break;
			if (_ctfRegistered.contains(phantom.getObjectId()))
				continue;
			CTF.addPlayer(phantom, "");
			_ctfRegistered.add(phantom.getObjectId());
			added++;
		}
		
		while (_ctfRegistered.size() < targetCount)
		{
			final PhantomOld bot = spawnEventPhantom(82698, 148638, -3473);
			if (bot == null)
				break;
			CTF.addPlayer(bot, "");
			_ctfRegistered.add(bot.getObjectId());
			added++;
		}
		
		if (added > 0 && Config.PHANTOM_CONSOLE_LOGS)
			_log.info("[Phantom][CTF] " + added + " bots registrados no CTF (total=" + _ctfRegistered.size() + ").");
	}
	
	private void handleBossEvent(List<PhantomOld> available)
	{
		final BossEvent bossEvent = BossEvent.getInstance();
		if (bossEvent == null)
			return;
		if (bossEvent.getState() != EventState.REGISTRATION)
		{
			if (bossEvent.getState() == EventState.INACTIVE && !_bossEventRegistered.isEmpty())
				despawnOnDemandSet(_bossEventRegistered);
			return;
		}
		
		int added = 0;
		for (PhantomOld phantom : available)
		{
			if (_bossEventRegistered.size() >= Config.PHANTOM_BOSSEVENT_MAX_BOTS)
				break;
			if (_bossEventRegistered.contains(phantom.getObjectId()))
				continue;
			if (bossEvent.addPlayer(phantom))
			{
				_bossEventRegistered.add(phantom.getObjectId());
				added++;
			}
		}
		
		while (_bossEventRegistered.size() < Config.PHANTOM_BOSSEVENT_MAX_BOTS)
		{
			final PhantomOld bot = spawnEventPhantom(82698, 148638, -3473);
			if (bot == null)
				break;
			if (bossEvent.addPlayer(bot))
			{
				_bossEventRegistered.add(bot.getObjectId());
				added++;
			}
			else
			{
				bot.despawnPlayer();
				break;
			}
		}
		
		if (added > 0 && Config.PHANTOM_CONSOLE_LOGS)
			_log.info("[Phantom][BossEvent] " + added + " bots registrados no BossEvent (total=" + _bossEventRegistered.size() + ").");
	}
	
	private void handleTournament(List<PhantomOld> available)
	{
		if (!ArenaTask._started)
		{
			if (!_tournamentSpawned.isEmpty())
				despawnOnDemandSet(_tournamentSpawned);
			return;
		}
		
		final int maxBots = Config.PHANTOM_TOURNAMENT_MAX_BOTS;
		while (available.size() < maxBots && _tournamentSpawned.size() < maxBots)
		{
			final PhantomOld bot = spawnEventPhantom(82698, 148638, -3473);
			if (bot == null)
				break;
			_tournamentSpawned.add(bot.getObjectId());
			available.add(bot);
		}
		
		int cursor = 0;
		java.util.Collections.shuffle(available);
		final int limit = Math.min(available.size(), maxBots);
		
		if (Config.PHANTOM_TOURNAMENT_MODES.contains("1x1") && cursor + 1 <= limit)
		{
			final PhantomOld p = available.get(cursor++);
			if (!Arena1x1.getInstance().isRegistered(p))
				Arena1x1.getInstance().register(p);
		}
		if (Config.PHANTOM_TOURNAMENT_MODES.contains("2x2") && cursor + 2 <= limit)
		{
			final PhantomOld p1 = available.get(cursor++);
			final PhantomOld p2 = available.get(cursor++);
			if (!Arena2x2.getInstance().isRegistered(p1) && !Arena2x2.getInstance().isRegistered(p2))
				Arena2x2.getInstance().register(p1, p2);
		}
		if (Config.PHANTOM_TOURNAMENT_MODES.contains("5x5") && cursor + 5 <= limit)
		{
			final PhantomOld p1 = available.get(cursor);
			if (!Arena5x5.getInstance().isRegistered(p1))
				Arena5x5.getInstance().register(available.get(cursor), available.get(cursor + 1), available.get(cursor + 2), available.get(cursor + 3), available.get(cursor + 4));
			cursor += 5;
		}
		if (Config.PHANTOM_TOURNAMENT_MODES.contains("9x9") && cursor + 9 <= limit)
		{
			final PhantomOld p1 = available.get(cursor);
			if (!Arena9x9.getInstance().isRegistered(p1))
				Arena9x9.getInstance().register(
					available.get(cursor), available.get(cursor + 1), available.get(cursor + 2),
					available.get(cursor + 3), available.get(cursor + 4), available.get(cursor + 5),
					available.get(cursor + 6), available.get(cursor + 7), available.get(cursor + 8));
		}
	}
}
