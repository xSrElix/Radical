package phantom;

import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledFuture;
import java.util.logging.Logger;

import com.l2jmega.Config;
import com.l2jmega.commons.concurrent.ThreadPool;
import com.l2jmega.events.Arena1x1;
import com.l2jmega.events.Arena2x2;
import com.l2jmega.events.Arena5x5;
import com.l2jmega.events.Arena9x9;
import com.l2jmega.events.CTF;
import com.l2jmega.gameserver.instancemanager.bossInstancedEvent.BossEvent;
import com.l2jmega.gameserver.instancemanager.bossInstancedEvent.BossEvent.EventState;
import com.l2jmega.gameserver.model.World;
import com.l2jmega.gameserver.model.actor.instance.Player;
import com.l2jmega.gameserver.model.olympiad.Olympiad;
import com.l2jmega.gameserver.model.olympiad.OlympiadManager;

/**
 * Single async scheduler coordinating Phantom participation in Olympiad, CTF, Tournament (Arena),
 * PvPEvent and BossEvent with full cleanup on despawn.
 */
public final class PhantomEventBridge
{
	private static final Logger _log = Logger.getLogger(PhantomEventBridge.class.getName());
	private static final PhantomEventBridge _instance = new PhantomEventBridge();
	
	private final Set<Integer> _olympiadRegistered = ConcurrentHashMap.newKeySet();
	private final Set<Integer> _bossEventRegistered = ConcurrentHashMap.newKeySet();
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
			&& !Config.ENABLE_PHANTOM_PVPEVENT && !Config.ENABLE_PHANTOM_BOSSEVENT)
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
		_bossEventRegistered.remove(id);
		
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
		final List<PhantomOld> available = PhantomPartyManager.getInstance().getOnlineRegisteredPhantoms();
		if (available.isEmpty())
			return;
		
		if (Config.ENABLE_PHANTOM_OLYMPIAD)
			handleOlympiad(available);
		if (Config.ENABLE_PHANTOM_BOSSEVENT)
			handleBossEvent(available);
		if (Config.ENABLE_PHANTOM_TOURNAMENT)
			handleTournament(available);
	}
	
	private void handleOlympiad(List<PhantomOld> available)
	{
		if (!Olympiad.getInstance().inCompPeriod())
		{
			_olympiadRegistered.clear();
			return;
		}
		
		// Clean disconnected entries
		_olympiadRegistered.removeIf(id -> {
			final Player p = World.getInstance().getPlayer(id);
			return p == null || !p.isOnline();
		});
		
		for (PhantomOld phantom : available)
		{
			if (_olympiadRegistered.size() >= Config.PHANTOM_OLYMPIAD_MAX_BOTS)
				break;
			if (_olympiadRegistered.contains(phantom.getObjectId()))
				continue;
			if (!phantom.isNoble())
				phantom.setNoble(true, false);
			if (OlympiadManager.getInstance().registerNoble(phantom, com.l2jmega.gameserver.model.olympiad.CompetitionType.NON_CLASSED))
				_olympiadRegistered.add(phantom.getObjectId());
		}
	}
	
	private void handleBossEvent(List<PhantomOld> available)
	{
		final BossEvent bossEvent = BossEvent.getInstance();
		if (bossEvent == null)
			return;
		if (bossEvent.getState() != EventState.REGISTRATION)
		{
			if (bossEvent.getState() == EventState.INACTIVE)
				_bossEventRegistered.clear();
			return;
		}
		
		for (PhantomOld phantom : available)
		{
			if (_bossEventRegistered.size() >= Config.PHANTOM_BOSSEVENT_MAX_BOTS)
				break;
			if (_bossEventRegistered.contains(phantom.getObjectId()))
				continue;
			if (bossEvent.addPlayer(phantom))
				_bossEventRegistered.add(phantom.getObjectId());
		}
	}
	
	private void handleTournament(List<PhantomOld> available)
	{
		int cursor = 0;
		final int maxBots = Math.min(available.size(), Config.PHANTOM_TOURNAMENT_MAX_BOTS);
		
		if (Config.PHANTOM_TOURNAMENT_MODES.contains("1x1") && cursor + 1 <= maxBots)
		{
			final PhantomOld p = available.get(cursor++);
			if (!Arena1x1.getInstance().isRegistered(p))
				Arena1x1.getInstance().register(p);
		}
		if (Config.PHANTOM_TOURNAMENT_MODES.contains("2x2") && cursor + 2 <= maxBots)
		{
			final PhantomOld p1 = available.get(cursor++);
			final PhantomOld p2 = available.get(cursor++);
			if (!Arena2x2.getInstance().isRegistered(p1) && !Arena2x2.getInstance().isRegistered(p2))
				Arena2x2.getInstance().register(p1, p2);
		}
		if (Config.PHANTOM_TOURNAMENT_MODES.contains("5x5") && cursor + 5 <= maxBots)
		{
			final PhantomOld p1 = available.get(cursor);
			if (!Arena5x5.getInstance().isRegistered(p1))
				Arena5x5.getInstance().register(available.get(cursor), available.get(cursor + 1), available.get(cursor + 2), available.get(cursor + 3), available.get(cursor + 4));
			cursor += 5;
		}
		if (Config.PHANTOM_TOURNAMENT_MODES.contains("9x9") && cursor + 9 <= maxBots)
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
