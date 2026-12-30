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
import com.l2jmega.gameserver.data.SkillTable;
import com.l2jmega.gameserver.instancemanager.CastleManager;
import com.l2jmega.gameserver.model.L2Skill;
import com.l2jmega.gameserver.model.World;
import com.l2jmega.gameserver.model.actor.Creature;
import com.l2jmega.gameserver.model.actor.ai.CtrlIntention;
import com.l2jmega.gameserver.model.actor.instance.ControlTower;
import com.l2jmega.gameserver.model.actor.instance.Door;
import com.l2jmega.gameserver.model.actor.instance.FlameTower;
import com.l2jmega.gameserver.model.actor.Npc;
import com.l2jmega.gameserver.model.actor.instance.Player;
import com.l2jmega.gameserver.model.entity.Castle;
import com.l2jmega.gameserver.model.entity.Siege;
import com.l2jmega.gameserver.model.entity.Siege.SiegeSide;
import com.l2jmega.gameserver.model.pledge.Clan;
import com.l2jmega.gameserver.model.zone.ZoneId;
import com.l2jmega.gameserver.skills.l2skills.L2SkillSiegeFlag;

/**
 * Coordinates real Phantom clans and alliances in Castle Sieges using a single async scheduled task.
 */
public final class PhantomSiegeManager
{
	private static final Logger _log = Logger.getLogger(PhantomSiegeManager.class.getName());
	private static final PhantomSiegeManager _instance = new PhantomSiegeManager();
	
	private static final int SKILL_SEAL_OF_RULER = 246;
	private static final int SKILL_BUILD_HEADQUARTERS = 247;
	
	private final Set<Integer> _activeSiegePhantoms = ConcurrentHashMap.newKeySet();
	private ScheduledFuture<?> _siegeTask;
	
	public static PhantomSiegeManager getInstance()
	{
		return _instance;
	}
	
	private PhantomSiegeManager()
	{
	}
	
	public synchronized void init()
	{
		if (!Config.ENABLE_PHANTOM_SIEGE)
			return;
		if (_siegeTask != null && !_siegeTask.isCancelled())
			return;
		
		_siegeTask = ThreadPool.scheduleAtFixedRate(this::siegeTick, 15000L, 10000L);
		if (Config.PHANTOM_CONSOLE_LOGS)
			_log.info("[Phantom][Siege] Iniciado (canCaptureCastle=" + Config.PHANTOM_SIEGE_CAN_CAPTURE_CASTLE + ").");
	}
	
	public void onPhantomDespawn(PhantomOld phantom)
	{
		if (phantom != null)
			_activeSiegePhantoms.remove(phantom.getObjectId());
	}
	
	private boolean isCastleAllowed(Castle castle)
	{
		if (castle == null)
			return false;
		if (Config.PHANTOM_SIEGE_ALLOWED_CASTLES.isEmpty())
			return true;
		final String castleName = castle.getName();
		final String castleId = String.valueOf(castle.getCastleId());
		for (String allowed : Config.PHANTOM_SIEGE_ALLOWED_CASTLES)
		{
			if (allowed.equalsIgnoreCase(castleName) || allowed.equals(castleId))
				return true;
		}
		return false;
	}
	
	private void siegeTick()
	{
		if (!Config.ENABLE_PHANTOM_SIEGE || !Config.ENABLE_PHANTOM_CLANS)
			return;
		
		final List<Clan> phantomClans = PhantomClanManager.getInstance().getPhantomClans();
		if (phantomClans.isEmpty())
			return;
		
		for (Castle castle : CastleManager.getInstance().getCastles())
		{
			if (!isCastleAllowed(castle))
				continue;
			
			final Siege siege = castle.getSiege();
			if (siege == null)
				continue;
			
			if (!siege.isInProgress())
			{
				handleRegistration(castle, siege, phantomClans);
			}
			else
			{
				handleActiveSiege(castle, siege, phantomClans);
			}
		}
	}
	
	private static int countRegisteredCastles(Clan clan)
	{
		if (clan == null)
			return 0;
		int count = 0;
		for (Castle c : CastleManager.getInstance().getCastles())
		{
			final Siege s = c.getSiege();
			if (s != null && s.checkSides(clan))
				count++;
		}
		return count;
	}
	
	private void handleRegistration(Castle castle, Siege siege, List<Clan> phantomClans)
	{
		int attCount = 0;
		int defCount = 0;
		for (Clan clan : phantomClans)
		{
			if (siege.checkSide(clan, SiegeSide.ATTACKER))
				attCount++;
			else if (siege.checkSides(clan, SiegeSide.DEFENDER, SiegeSide.PENDING, SiegeSide.OWNER))
				defCount++;
		}
		
		for (Clan clan : phantomClans)
		{
			if (clan.hasCastle() || siege.checkSides(clan))
				continue;
			if (countRegisteredCastles(clan) >= Config.PHANTOM_SIEGE_MAX_CASTLES_PER_CLAN)
				continue;
			
			if (attCount < Config.PHANTOM_SIEGE_MAX_ATTACKER_CLANS)
			{
				siege.registerClan(clan, SiegeSide.ATTACKER);
				attCount++;
				if (Config.PHANTOM_CONSOLE_LOGS)
					_log.info("[Phantom][Siege] Clan " + clan.getName() + " registrado como ATTACKER em " + castle.getName() + ".");
			}
			else if (castle.getOwnerId() > 0 && defCount < Config.PHANTOM_SIEGE_MAX_DEFENDER_CLANS)
			{
				siege.registerClan(clan, SiegeSide.DEFENDER);
				defCount++;
				if (Config.PHANTOM_CONSOLE_LOGS)
					_log.info("[Phantom][Siege] Clan " + clan.getName() + " registrado como DEFENDER em " + castle.getName() + ".");
			}
		}
	}
	
	private void handleActiveSiege(Castle castle, Siege siege, List<Clan> phantomClans)
	{
		for (Clan clan : phantomClans)
		{
			final boolean isAttacker = siege.checkSide(clan, SiegeSide.ATTACKER);
			final boolean isDefender = siege.checkSides(clan, SiegeSide.DEFENDER, SiegeSide.OWNER);
			if (!isAttacker && !isDefender)
				continue;
			
			final Set<Integer> memberIds = PhantomClanManager.getInstance().getOnlineMembers(clan.getClanId());
			if (memberIds.isEmpty())
				continue;
			
			final PhantomOld leader = PhantomClanManager.getInstance().getClanLeader(clan.getClanId());
			for (int objId : memberIds)
			{
				final Player p = World.getInstance().getPlayer(objId);
				if (!(p instanceof PhantomOld) || !p.isOnline() || p.isDead())
					continue;
				
				final PhantomOld phantom = (PhantomOld) p;
				_activeSiegePhantoms.add(phantom.getObjectId());
				runSiegeAiForPhantom(phantom, castle, siege, clan, isAttacker, phantom == leader);
			}
		}
	}
	
	private void runSiegeAiForPhantom(PhantomOld phantom, Castle castle, Siege siege, Clan clan, boolean isAttacker, boolean isLeader)
	{
		final PhantomClassProfile.Profile profile = PhantomClassProfile.getProfile(phantom.getClassId());
		
		// Mandatory priority: Support classes (CARDINAL / DOMINATOR) heal/buff nearby allies on the same Siege side
		// BEFORE attacking gates (Door) or towers (ControlTower / FlameTower).
		if (profile.archetype == PhantomClassProfile.Archetype.SUPPORT)
		{
			if (PhantomClassProfile.trySupportNearbyAlly(phantom, profile))
				return;
		}
		
		// Find enemy players on the opposite side of the Siege
		final List<Player> enemies = new ArrayList<>();
		for (Player candidate : phantom.getKnownTypeInRadius(Player.class, 1200))
		{
			if (candidate == null || candidate == phantom || candidate.isDead() || candidate.isSpawnProtected())
				continue;
			if (PhantomClassProfile.isAlly(phantom, candidate))
				continue;
			enemies.add(candidate);
		}
		
		if (isAttacker)
		{
			// Leader attempts to place Siege Flag in HQ zone if none exists
			if (isLeader && clan.getFlag() == null && phantom.isInsideZone(ZoneId.HQ) && L2SkillSiegeFlag.checkIfOkToPlaceFlag(phantom, true))
			{
				final L2Skill flagSkill = SkillTable.getInstance().getInfo(SKILL_BUILD_HEADQUARTERS, 1);
				if (flagSkill != null)
				{
					phantom.useMagic(flagSkill, true, false);
					return;
				}
			}
			
			// Attack nearby defending players using Anti-Zerg
			if (!enemies.isEmpty())
			{
				final Player target = PhantomClassProfile.selectBalancedTarget(phantom, enemies);
				if (target != null)
				{
					PhantomClassProfile.assignTarget(phantom, target);
					PhantomClassProfile.executeCombatTick(phantom, target);
					return;
				}
			}
			
			// Break closed castle gates first so GeoEngine path opens
			for (Door door : castle.getDoors())
			{
				if (door != null && !door.isOpened() && door.getCurrentHp() > 0 && phantom.isInsideRadius(door.getX(), door.getY(), door.getZ(), 1800, false, false))
				{
					phantom.setTarget(door);
					PhantomClassProfile.executeCombatTick(phantom, door);
					return;
				}
			}
			
			// Destroy Control / Flame Towers
			for (Creature tower : findAliveTowers(phantom))
			{
				phantom.setTarget(tower);
				PhantomClassProfile.executeCombatTick(phantom, tower);
				return;
			}
			
			// Leader attempts Seal of Ruler (246) on artifact if allowed by config
			if (isLeader && Config.PHANTOM_SIEGE_CAN_CAPTURE_CASTLE)
			{
				PhantomClanManager.getInstance().grantLeaderSiegeSkills(phantom);
				for (Npc npc : phantom.getKnownTypeInRadius(Npc.class, 1200))
				{
					if (npc != null && castle.getArtifacts().contains(npc.getNpcId()))
					{
						final L2Skill seal = phantom.getSkill(SKILL_SEAL_OF_RULER);
						if (seal != null && !phantom.isSkillDisabled(seal))
						{
							phantom.setTarget(npc);
							if (phantom.isInsideRadius(npc.getX(), npc.getY(), npc.getZ(), 150, false, false))
								phantom.useMagic(seal, true, false);
							else
								phantom.getAI().setIntention(CtrlIntention.FOLLOW, npc);
							return;
						}
					}
				}
			}
		}
		else
		{
			// Defender highest priority: interrupt any attacker casting Seal of Ruler (246)
			for (Player enemy : enemies)
			{
				if (enemy.isCastingNow() && enemy.getLastSkillCast() != null && enemy.getLastSkillCast().getId() == SKILL_SEAL_OF_RULER)
				{
					PhantomClassProfile.assignTarget(phantom, enemy);
					PhantomClassProfile.executeCombatTick(phantom, enemy);
					return;
				}
			}
			
			// Otherwise fight attackers with Anti-Zerg
			if (!enemies.isEmpty())
			{
				final Player target = PhantomClassProfile.selectBalancedTarget(phantom, enemies);
				if (target != null)
				{
					PhantomClassProfile.assignTarget(phantom, target);
					PhantomClassProfile.executeCombatTick(phantom, target);
				}
			}
		}
	}
	
	private static List<Creature> findAliveTowers(PhantomOld phantom)
	{
		final List<Creature> result = new ArrayList<>();
		for (ControlTower ct : phantom.getKnownTypeInRadius(ControlTower.class, 1200))
		{
			if (ct != null && !ct.isDead())
				result.add(ct);
		}
		for (FlameTower ft : phantom.getKnownTypeInRadius(FlameTower.class, 1200))
		{
			if (ft != null && !ft.isDead())
				result.add(ft);
		}
		return result;
	}
}
