package phantom;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ScheduledFuture;
import java.util.logging.Logger;

import com.l2jmega.Config;
import com.l2jmega.commons.concurrent.ThreadPool;
import com.l2jmega.commons.random.Rnd;
import com.l2jmega.gameserver.instancemanager.RaidBossSpawnManager;
import com.l2jmega.gameserver.instancemanager.RaidBossSpawnManager.StatusEnum;
import com.l2jmega.gameserver.model.actor.instance.RaidBoss;
import com.l2jmega.gameserver.model.location.Location;

/**
 * Coordinates Phantom parties to hunt live Raid Bosses using a single async scheduled task.
 */
public final class PhantomRaidBossManager
{
	private static final Logger _log = Logger.getLogger(PhantomRaidBossManager.class.getName());
	private static final PhantomRaidBossManager _instance = new PhantomRaidBossManager();
	
	private ScheduledFuture<?> _checkTask;
	private volatile int _activeBossId = 0;
	private volatile long _activeStartTime = 0L;
	
	public static PhantomRaidBossManager getInstance()
	{
		return _instance;
	}
	
	private PhantomRaidBossManager()
	{
	}
	
	public synchronized void init()
	{
		if (!Config.ENABLE_PHANTOM_RAIDBOSS)
			return;
		if (_checkTask != null && !_checkTask.isCancelled())
			return;
		
		final long intervalMs = Config.PHANTOM_RAIDBOSS_CHECK_INTERVAL * 1000L;
		_checkTask = ThreadPool.scheduleAtFixedRate(this::raidCheckTick, intervalMs, intervalMs);
		if (Config.PHANTOM_CONSOLE_LOGS)
			_log.info("[Phantom][RaidBoss] Iniciado (intervalo=" + Config.PHANTOM_RAIDBOSS_CHECK_INTERVAL + "s, minMembros=" + Config.PHANTOM_RAIDBOSS_MIN_MEMBERS + ").");
	}
	
	private void raidCheckTick()
	{
		if (!Config.ENABLE_PHANTOM_RAIDBOSS)
			return;
		
		final long now = System.currentTimeMillis();
		if (_activeBossId != 0)
		{
			final StatusEnum status = RaidBossSpawnManager.getInstance().getRaidBossStatusId(_activeBossId);
			final boolean timedOut = (now - _activeStartTime) > (Config.PHANTOM_RAIDBOSS_TIMEOUT * 1000L);
			if (status != StatusEnum.ALIVE || timedOut)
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
		if (available.size() < Config.PHANTOM_RAIDBOSS_MIN_MEMBERS)
			return;
		
		final List<RaidBoss> aliveBosses = RaidBossSpawnManager.getInstance().getAliveBossesSnapshot();
		if (aliveBosses.isEmpty())
			return;
		
		final List<RaidBoss> candidates = new ArrayList<>();
		for (RaidBoss boss : aliveBosses)
		{
			if (boss == null || boss.isDead())
				continue;
			final int npcId = boss.getNpcId();
			if (Config.PHANTOM_RAIDBOSS_BLOCKED_IDS.contains(npcId))
				continue;
			if (!Config.PHANTOM_RAIDBOSS_ALLOWED_IDS.isEmpty() && !Config.PHANTOM_RAIDBOSS_ALLOWED_IDS.contains(npcId))
				continue;
			candidates.add(boss);
		}
		if (candidates.isEmpty())
			return;
		
		final RaidBoss chosen = candidates.get(Rnd.get(candidates.size()));
		_activeBossId = chosen.getNpcId();
		_activeStartTime = now;
		
		final Location bossLoc = chosen.getPosition();
		final int groupSize = Math.min(available.size(), Math.max(Config.PHANTOM_RAIDBOSS_MIN_MEMBERS, 9));
		for (int i = 0; i < groupSize; i++)
		{
			final PhantomOld phantom = available.get(i);
			if (!phantom.isOnline() || phantom.isDead())
				continue;
			phantom.setTarget(chosen);
			phantom.teleToLocation(bossLoc.getX() + Rnd.get(-180, 180), bossLoc.getY() + Rnd.get(-180, 180), bossLoc.getZ() + 20, 0);
			PhantomClassProfile.executeCombatTick(phantom, chosen);
		}
		
		if (Config.PHANTOM_CONSOLE_LOGS)
			_log.info("[Phantom][RaidBoss] " + groupSize + " bots enviados para " + chosen.getName() + " (" + _activeBossId + ").");
	}
}
