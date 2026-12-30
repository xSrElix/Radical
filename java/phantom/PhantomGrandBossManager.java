package phantom;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledFuture;
import java.util.logging.Logger;

import com.l2jmega.Config;
import com.l2jmega.commons.concurrent.ThreadPool;
import com.l2jmega.commons.random.Rnd;
import com.l2jmega.gameserver.instancemanager.GrandBossManager;
import com.l2jmega.gameserver.instancemanager.ZoneManager;
import com.l2jmega.gameserver.model.actor.instance.GrandBoss;
import com.l2jmega.gameserver.model.location.Location;
import com.l2jmega.gameserver.model.zone.type.L2BossZone;

/**
 * Coordinates Phantom parties to safely engage active Grand Bosses while respecting L2BossZone entry rules.
 */
public final class PhantomGrandBossManager
{
	private static final Logger _log = Logger.getLogger(PhantomGrandBossManager.class.getName());
	private static final PhantomGrandBossManager _instance = new PhantomGrandBossManager();
	
	private final Map<Integer, L2BossZone> _activeZoneByPhantom = new ConcurrentHashMap<>();
	private ScheduledFuture<?> _checkTask;
	private volatile int _activeBossId = 0;
	private volatile long _activeStartTime = 0L;
	
	public static PhantomGrandBossManager getInstance()
	{
		return _instance;
	}
	
	private PhantomGrandBossManager()
	{
	}
	
	public synchronized void init()
	{
		if (!Config.ENABLE_PHANTOM_GRANDBOSS)
			return;
		if (_checkTask != null && !_checkTask.isCancelled())
			return;
		
		final long intervalMs = Config.PHANTOM_GRANDBOSS_CHECK_INTERVAL * 1000L;
		_checkTask = ThreadPool.scheduleAtFixedRate(this::grandBossTick, intervalMs, intervalMs);
		if (Config.PHANTOM_CONSOLE_LOGS)
			_log.info("[Phantom][GrandBoss] Iniciado (intervalo=" + Config.PHANTOM_GRANDBOSS_CHECK_INTERVAL + "s).");
	}
	
	/**
	 * Removes this phantom from any L2BossZone tracking on despawn to avoid orphan entries.
	 */
	public void onPhantomDespawn(PhantomOld phantom)
	{
		if (phantom == null)
			return;
		final L2BossZone zone = _activeZoneByPhantom.remove(phantom.getObjectId());
		if (zone != null)
			zone.removePlayer(phantom);
	}
	
	private void grandBossTick()
	{
		if (!Config.ENABLE_PHANTOM_GRANDBOSS || Config.PHANTOM_GRANDBOSS_ALLOWED_IDS.isEmpty())
			return;
		
		final long now = System.currentTimeMillis();
		if (_activeBossId != 0)
		{
			final GrandBoss active = GrandBossManager.getInstance().getBoss(_activeBossId);
			final boolean timedOut = (now - _activeStartTime) > (Config.PHANTOM_GRANDBOSS_TIMEOUT * 1000L);
			if (active == null || active.isDead() || !active.isVisible() || timedOut)
			{
				_activeBossId = 0;
				_activeStartTime = 0L;
			}
			else
			{
				return;
			}
		}
		
		final List<PhantomOld> available = PhantomPartyManager.getInstance().getOnlineRegisteredPhantoms();
		if (available.size() < Config.PHANTOM_GRANDBOSS_MIN_MEMBERS)
			return;
		
		final List<GrandBoss> candidates = new ArrayList<>();
		for (int bossId : Config.PHANTOM_GRANDBOSS_ALLOWED_IDS)
		{
			final GrandBoss boss = GrandBossManager.getInstance().getBoss(bossId);
			// Verify boss is actually spawned, alive and visible in the arena (avoids DORMANT rooms)
			if (boss == null || boss.isDead() || !boss.isVisible())
				continue;
			final int status = GrandBossManager.getInstance().getBossStatus(bossId);
			if (status == 2 || status == 3) // DEAD / WAITING closed state guard
				continue;
			candidates.add(boss);
		}
		if (candidates.isEmpty())
			return;
		
		final GrandBoss chosen = candidates.get(Rnd.get(candidates.size()));
		final L2BossZone zone = ZoneManager.getInstance().getZone(chosen, L2BossZone.class);
		if (zone != null && !Config.PHANTOM_GRANDBOSS_ALLOW_ZONE_ENTRY)
			return;
		
		_activeBossId = chosen.getNpcId();
		_activeStartTime = now;
		
		final Location bossLoc = chosen.getPosition();
		final int groupSize = Math.min(available.size(), Config.PHANTOM_GRANDBOSS_MAX_MEMBERS);
		for (int i = 0; i < groupSize; i++)
		{
			final PhantomOld phantom = available.get(i);
			if (!phantom.isOnline() || phantom.isDead())
				continue;
			if (zone != null && Config.PHANTOM_GRANDBOSS_ALLOW_ZONE_ENTRY)
			{
				zone.allowPlayerEntry(phantom, Config.PHANTOM_GRANDBOSS_TIMEOUT);
				_activeZoneByPhantom.put(phantom.getObjectId(), zone);
			}
			phantom.setTarget(chosen);
			phantom.teleToLocation(bossLoc.getX() + Rnd.get(-220, 220), bossLoc.getY() + Rnd.get(-220, 220), bossLoc.getZ() + 20, 0);
			PhantomClassProfile.executeCombatTick(phantom, chosen);
		}
		
		if (Config.PHANTOM_CONSOLE_LOGS)
			_log.info("[Phantom][GrandBoss] " + groupSize + " bots autorizados na L2BossZone para " + chosen.getName() + " (" + _activeBossId + ").");
	}
}
