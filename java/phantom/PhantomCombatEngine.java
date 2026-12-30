package phantom;

import com.l2jmega.Config;
import com.l2jmega.commons.concurrent.ThreadPool;
import com.l2jmega.commons.random.Rnd;
import com.l2jmega.events.CTF;
import com.l2jmega.events.TvT;
import com.l2jmega.gameserver.geoengine.GeoEngine;
import com.l2jmega.gameserver.model.actor.ai.CtrlIntention;
import com.l2jmega.gameserver.model.actor.instance.Monster;
import com.l2jmega.gameserver.model.actor.instance.Player;

/**
 * Unified, allocation-free combat AI engine for Phantom players across Open PvP, TvT and Farm.
 * Uses the existing per-phantom async scheduler (PhantomOld.scheduleAiTask), O(1) Anti-Zerg
 * tracking and GeoEngine short-circuiting to minimize CPU and GC overhead.
 */
public final class PhantomCombatEngine
{
	public enum Mode
	{
		PVP,
		TVT,
		CTF,
		FARM
	}
	
	private PhantomCombatEngine()
	{
	}
	
	public static void scheduleNext(final Player player, final Runnable task, final long delayMs)
	{
		if (player == null || !player.isOnline())
			return;
		if (player instanceof PhantomOld)
			((PhantomOld) player).scheduleAiTask(task, Math.max(100L, delayMs));
		else
			ThreadPool.schedule(task, Math.max(100L, delayMs));
	}
	
	private static void cancelAndRelease(final Player player)
	{
		if (player instanceof PhantomOld)
		{
			final PhantomOld phantom = (PhantomOld) player;
			PhantomClassProfile.releaseTarget(phantom);
			phantom.cancelAiTask();
		}
	}
	
	public static boolean isValidPvpTarget(final Player player, final Player candidate)
	{
		if (player == null || candidate == null || candidate == player || candidate.isDead() || candidate.isPhantomAntBot())
			return false;
		if (candidate.isGM() && candidate.getAppearance().getInvisible())
			return false;
		// Tournament Arena: allow fighting opponent even without PvP flag/karma/spawn protection
		if (player.isArenaAttack() && candidate.isArenaAttack())
			return !PhantomClassProfile.isAlly(player, candidate);
		if (candidate.isSpawnProtected())
			return false;
		if (candidate.getPvpFlag() <= 0 && candidate.getKarma() <= 0)
			return false;
		if ((candidate._inEventTvT && (TvT.is_started() || TvT.is_teleport())) || (candidate._inEventCTF && (CTF.is_started() || CTF.is_teleport())))
			return false;
		return !PhantomClassProfile.isAlly(player, candidate);
	}
	
	public static boolean isValidTvtTarget(final Player player, final Player candidate)
	{
		if (player == null || candidate == null || candidate == player || candidate.isDead() || candidate.isPhantomAntBot())
			return false;
		if (candidate.getAppearance().getInvisible())
			return false;
		if (!candidate._inEventTvT || player._teamNameTvT == null || player._teamNameTvT.equals(candidate._teamNameTvT))
			return false;
		return true;
	}
	
	public static boolean isValidCtfTarget(final Player player, final Player candidate)
	{
		if (player == null || candidate == null || candidate == player || candidate.isDead() || candidate.isPhantomAntBot())
			return false;
		if (candidate.getAppearance().getInvisible())
			return false;
		if (!candidate._inEventCTF || player._teamNameCTF == null || player._teamNameCTF.equals(candidate._teamNameCTF))
			return false;
		return true;
	}
	
	public static boolean findAndEngage(final Player player, final Mode mode)
	{
		if (player == null || !player.isOnline() || player.isDead() || player.isAttackP())
		{
			cancelAndRelease(player);
			return false;
		}
		if (mode == Mode.TVT && (!player._inEventTvT || !TvT.is_started()))
		{
			cancelAndRelease(player);
			return false;
		}
		if (mode == Mode.TVT)
		{
			player.setIsInvul(false);
			player.setStopArena(false);
		}
		if (mode == Mode.CTF && (!player._inEventCTF || !CTF.is_started()))
		{
			cancelAndRelease(player);
			return false;
		}
		
		if (mode == Mode.FARM)
			return findAndEngageFarm(player);
		if (mode == Mode.CTF)
			return findAndEngageCtf(player);
		
		return findAndEngagePlayerTarget(player, mode);
	}
	
	private static boolean findAndEngageCtf(final Player player)
	{
		final int myTeamIdx = CTF._teams.indexOf(player._teamNameCTF);
		if (myTeamIdx < 0)
		{
			cancelAndRelease(player);
			return false;
		}
		
		// 1. Carrying enemy flag -> deliver via processInFlagRange() when in range, else sprint straight to own base
		if (player._haveFlagCTF && myTeamIdx < CTF._flagsX.size())
		{
			final int fx = CTF._flagsX.get(myTeamIdx);
			final int fy = CTF._flagsY.get(myTeamIdx);
			final int fz = CTF._flagsZ.get(myTeamIdx);
			if (player.isInsideRadius(fx, fy, fz, 150, false, false))
			{
				CTF.processInFlagRange(player);
			}
			else
			{
				player.setRunning();
				player.getAI().setIntention(CtrlIntention.MOVE_TO, new com.l2jmega.gameserver.model.location.Location(fx, fy, fz));
			}
			scheduleNext(player, () -> findAndEngage(player, Mode.CTF), PhantomClassProfile.humanDelay(750, 1200));
			return true;
		}
		
		// 2. If recently attacked, fight back in self-defense
		if (player instanceof PhantomOld)
		{
			final Player attacker = PhantomClassProfile.getPriorityAttacker((PhantomOld) player);
			if (attacker != null && isValidCtfTarget(player, attacker))
			{
				PhantomClassProfile.assignTarget((PhantomOld) player, attacker);
				player.setTarget(attacker);
				final int delay = PhantomClassProfile.executeCombatTick((PhantomOld) player, attacker);
				scheduleNext(player, () -> findAndEngage(player, Mode.CTF), Math.max(450, delay));
				return true;
			}
		}
		
		// 3. If already inside enemy flag range and flag is at base, capture it immediately
		for (int i = 0; i < CTF._teams.size() && i < CTF._flagsX.size(); i++)
		{
			if (i == myTeamIdx)
				continue;
			final int ex = CTF._flagsX.get(i);
			final int ey = CTF._flagsY.get(i);
			final int ez = CTF._flagsZ.get(i);
			if (i < CTF._flagsTaken.size() && !CTF._flagsTaken.get(i) && player.isInsideRadius(ex, ey, ez, 150, false, false))
			{
				CTF.processInFlagRange(player);
				scheduleNext(player, () -> findAndEngage(player, Mode.CTF), PhantomClassProfile.humanDelay(700, 1100));
				return true;
			}
		}
		
		// 4. Prioritise running to enemy flag based on PhantomCTFFlagPriority
		if (Rnd.get(100) < Config.PHANTOM_CTF_FLAG_PRIORITY)
		{
			for (int i = 0; i < CTF._teams.size() && i < CTF._flagsX.size(); i++)
			{
				if (i == myTeamIdx)
					continue;
				if (i < CTF._flagsTaken.size() && !CTF._flagsTaken.get(i))
				{
					player.setRunning();
					player.getAI().setIntention(CtrlIntention.MOVE_TO, new com.l2jmega.gameserver.model.location.Location(
						CTF._flagsX.get(i) + Rnd.get(-60, 60), CTF._flagsY.get(i) + Rnd.get(-60, 60), CTF._flagsZ.get(i)));
					scheduleNext(player, () -> findAndEngage(player, Mode.CTF), PhantomClassProfile.humanDelay(1000, 1600));
					return true;
				}
			}
		}
		
		// 5. Otherwise engage nearest enemy player in CTF
		return findAndEngagePlayerTarget(player, Mode.CTF);
	}
	
	/**
	 * Allocation-free target selection for Open PvP and TvT with Anti-Zerg O(1) lookup
	 * and GeoEngine short-circuiting.
	 */
	private static boolean findAndEngagePlayerTarget(final Player player, final Mode mode)
	{
		final int px = player.getX();
		final int py = player.getY();
		final int currentTrackedId = (player instanceof PhantomOld) ? ((PhantomOld) player).getTrackedTargetId() : 0;
		
		Player best = null;
		double bestScore = Double.MAX_VALUE;
		
		for (Player candidate : player.getKnownType(Player.class))
		{
			if (mode == Mode.TVT)
			{
				if (!isValidTvtTarget(player, candidate))
					continue;
			}
			else if (mode == Mode.CTF)
			{
				if (!isValidCtfTarget(player, candidate))
					continue;
			}
			else
			{
				if (!isValidPvpTarget(player, candidate))
					continue;
			}
			
			final double dx = candidate.getX() - px;
			final double dy = candidate.getY() - py;
			final double dist = Math.hypot(dx, dy);
			if (dist >= 6000.0)
				continue;
			
			// In TvT, only pick targets within effective combat range and clear LoS;
			// otherwise fall through to best == null so GeoEngine.findPath advances around walls/gates.
			if (mode == Mode.TVT && dist > 1400.0)
				continue;
			
			double score = dist;
			
			if (candidate.isInvul())
				score += 5000.0;
			
			int attackers = PhantomClassProfile.getAttackerCount(candidate.getObjectId());
			if (currentTrackedId == candidate.getObjectId() && attackers > 0)
				attackers--;
			
			if (attackers >= Config.PHANTOM_MAX_ATTACKERS_PER_TARGET)
				score += 2200.0 + ((attackers - Config.PHANTOM_MAX_ATTACKERS_PER_TARGET) * 900.0);
			else
				score += attackers * 220.0;
			
			score += Rnd.get(0, 450);
			
			// Short-circuit: skip expensive GeoEngine raycast if candidate cannot beat bestScore
			if (score >= bestScore)
				continue;
			
			if (mode == Mode.TVT)
			{
				if (!GeoEngine.getInstance().canSeeTarget(player, candidate))
					continue;
			}
			else if (dist > 1800.0 || !GeoEngine.getInstance().canSeeTarget(player, candidate))
				score += 1800.0;
			
			if (score < bestScore)
			{
				bestScore = score;
				best = candidate;
			}
		}
		
		if (best == null)
		{
			if (player instanceof PhantomOld)
				PhantomClassProfile.releaseTarget((PhantomOld) player);
			player.setTarget(null);
			
			// In TvT, advance toward an alive enemy from the opposing team instead of standing idle at spawn
			if (mode == Mode.TVT)
			{
				Player enemy = null;
				double minDistSq = Double.MAX_VALUE;
				synchronized (TvT._players)
				{
					for (Player p : TvT._players)
					{
						if (!isValidTvtTarget(player, p))
							continue;
						final double dSq = player.getPlanDistanceSq(p.getX(), p.getY());
						if (dSq < minDistSq)
						{
							minDistSq = dSq;
							enemy = p;
						}
					}
				}
				int goalX = 0, goalY = 0, goalZ = player.getZ();
				boolean hasGoal = false;
				
				if (enemy != null)
				{
					goalX = enemy.getX();
					goalY = enemy.getY();
					goalZ = enemy.getZ();
					hasGoal = true;
				}
				else
				{
					final int myTeamIdx = TvT._teams.indexOf(player._teamNameTvT);
					if (myTeamIdx >= 0 && TvT._teamsX.size() >= 2)
					{
						final int oppIdx = (myTeamIdx == 0) ? 1 : 0;
						goalX = (TvT._teamsX.get(myTeamIdx) + TvT._teamsX.get(oppIdx)) / 2;
						goalY = (TvT._teamsY.get(myTeamIdx) + TvT._teamsY.get(oppIdx)) / 2;
						goalZ = (TvT._teamsZ.get(myTeamIdx) + TvT._teamsZ.get(oppIdx)) / 2;
						hasGoal = true;
					}
				}
				
				if (hasGoal)
				{
					final int pz = player.getZ();
					final double dx = (goalX + Rnd.get(-180, 180)) - px;
					final double dy = (goalY + Rnd.get(-180, 180)) - py;
					final double dist = Math.hypot(dx, dy);
					final double step = Math.min(1200.0, Math.max(1.0, dist));
					final int stepX = px + (int) ((dx / Math.max(1.0, dist)) * step);
					final int stepY = py + (int) ((dy / Math.max(1.0, dist)) * step);
					com.l2jmega.gameserver.model.location.Location moveLoc = GeoEngine.getInstance().canMoveToTargetLoc(px, py, pz, stepX, stepY, goalZ);
					
					// If straight-line check is blocked by wall/pillar/Z-step, fall back to real pathfinding
					if (moveLoc == null || Math.hypot(moveLoc.getX() - px, moveLoc.getY() - py) < 80.0)
					{
						final java.util.List<com.l2jmega.gameserver.model.location.Location> path = GeoEngine.getInstance().findPath(px, py, pz, goalX, goalY, goalZ, true);
						if (path != null && !path.isEmpty())
						{
							for (com.l2jmega.gameserver.model.location.Location wp : path)
							{
								if (wp != null && Math.hypot(wp.getX() - px, wp.getY() - py) >= 60.0)
								{
									moveLoc = wp;
									break;
								}
							}
						}
					}
					
					player.setRunning();
					if (moveLoc != null && Math.hypot(moveLoc.getX() - px, moveLoc.getY() - py) >= 60.0)
						player.getAI().setIntention(CtrlIntention.MOVE_TO, moveLoc);
					else
						player.rndWalkMonster();
					
					scheduleNext(player, () -> findAndEngage(player, mode), 800L);
					return false;
				}
			}
			
			player.stopMove(null);
			player.getAI().setIntention(CtrlIntention.FOLLOW, null);
			
			if (Rnd.get(100) < Config.PHANTOM_MAGE_RANDOM_WALK)
			{
				if (player.isSpawnProtected())
					player.setSpawnProtection(false);
				player.rndWalkMonster();
				scheduleNext(player, () -> findAndEngage(player, mode), PhantomClassProfile.humanDelay(1600, 2400));
			}
			else
			{
				scheduleNext(player, () -> findAndEngage(player, mode), PhantomClassProfile.humanDelay(800, 1400));
			}
			return false;
		}
		
		final Player target = best;
		if (player instanceof PhantomOld)
			PhantomClassProfile.assignTarget((PhantomOld) player, target);
		player.setTarget(target);
		player.setRunning();
		scheduleNext(player, () -> combatTick(player, target, mode), PhantomClassProfile.humanDelay(650, 1350));
		return true;
	}
	
	private static void combatTick(final Player player, final Player target, final Mode mode)
	{
		if (player == null || !player.isOnline() || player.isDead())
		{
			cancelAndRelease(player);
			return;
		}
		if (mode == Mode.TVT && (!player._inEventTvT || !TvT.is_started()))
		{
			cancelAndRelease(player);
			return;
		}
		
		if (!(player instanceof PhantomOld))
			return;
		
		final PhantomOld phantom = (PhantomOld) player;
		final Player priority = PhantomClassProfile.getPriorityAttacker(phantom);
		final Player activeTarget;
		if (mode == Mode.TVT)
			activeTarget = (priority != null && isValidTvtTarget(phantom, priority)) ? priority : target;
		else if (mode == Mode.CTF)
			activeTarget = (priority != null && isValidCtfTarget(phantom, priority)) ? priority : target;
		else
			activeTarget = (priority != null && isValidPvpTarget(phantom, priority)) ? priority : target;
		
		if (activeTarget == null || !activeTarget.isOnline() || activeTarget.isDead()
			|| (mode == Mode.PVP && !phantom.isArenaAttack() && ((activeTarget._inEventTvT && TvT.is_started()) || (activeTarget._inEventCTF && CTF.is_started())))
			|| (!phantom.isArenaAttack() && PhantomClassProfile.shouldSwitchTarget(phantom, activeTarget)))
		{
			PhantomClassProfile.releaseTarget(phantom);
			phantom.stopMove(null);
			phantom.setTarget(null);
			scheduleNext(phantom, () -> findAndEngage(phantom, mode), phantom.isArenaAttack() ? PhantomClassProfile.humanDelay(350, 600) : PhantomClassProfile.humanDelay(350, 850));
			return;
		}
		
		PhantomClassProfile.assignTarget(phantom, activeTarget);
		final int delay = PhantomClassProfile.executeCombatTick(phantom, activeTarget);
		if (delay > 0)
		{
			if (activeTarget.isDead() || phantom.getTarget() == null)
			{
				PhantomClassProfile.releaseTarget(phantom);
				scheduleNext(phantom, () -> findAndEngage(phantom, mode), delay);
			}
			else
			{
				scheduleNext(phantom, () -> combatTick(phantom, activeTarget, mode), delay);
			}
		}
	}
	
	private static boolean findAndEngageFarm(final Player player)
	{
		// Assist party leader's mob target so the entire L2Party focuses the same monster
		if (player.getParty() != null && player.getParty().getLeader() != null && player.getParty().getLeader() != player)
		{
			final com.l2jmega.gameserver.model.WorldObject leaderTarget = player.getParty().getLeader().getTarget();
			if (leaderTarget instanceof Monster && !((Monster) leaderTarget).isDead())
			{
				final Monster mob = (Monster) leaderTarget;
				player.setTarget(mob);
				player.setRunning();
				scheduleNext(player, () -> farmTick(player, mob), PhantomClassProfile.humanDelay(550, 1050));
				return true;
			}
		}
		
		// If attacked by a rival player in PartyZone / Farm, defend yourself (or dispute spot by config chance)
		if (player instanceof PhantomOld)
		{
			final Player attacker = PhantomClassProfile.getPriorityAttacker((PhantomOld) player);
			if (attacker != null && isValidPvpTarget(player, attacker))
			{
				PhantomClassProfile.assignTarget((PhantomOld) player, attacker);
				player.setTarget(attacker);
				final int delay = PhantomClassProfile.executeCombatTick((PhantomOld) player, attacker);
				scheduleNext(player, () -> findAndEngage(player, Mode.FARM), Math.max(450, delay));
				return true;
			}
		}
		
		final int px = player.getX();
		final int py = player.getY();
		Monster best = null;
		double bestScore = 6000.0;
		
		for (Monster mob : player.getKnownType(Monster.class))
		{
			if (mob == null || mob.isDead())
				continue;
			final double dx = mob.getX() - px;
			final double dy = mob.getY() - py;
			final double dist = Math.hypot(dx, dy);
			if (dist >= bestScore)
				continue;
			
			double score = dist;
			if (dist > 1500.0 || !GeoEngine.getInstance().canSeeTarget(player, mob))
				score += 1800.0;
			
			if (score < bestScore)
			{
				bestScore = score;
				best = mob;
			}
		}
		
		if (best == null)
		{
			player.stopMove(null);
			player.setTarget(null);
			player.getAI().setIntention(CtrlIntention.FOLLOW, null);
			
			if (Rnd.get(100) < 90)
			{
				player.rndWalkMonster();
				scheduleNext(player, () -> findAndEngage(player, Mode.FARM), PhantomClassProfile.humanDelay(1600, 2400));
			}
			else
			{
				scheduleNext(player, () -> findAndEngage(player, Mode.FARM), PhantomClassProfile.humanDelay(800, 1400));
			}
			return false;
		}
		
		final Monster target = best;
		player.setTarget(target);
		player.setRunning();
		scheduleNext(player, () -> farmTick(player, target), PhantomClassProfile.humanDelay(650, 1250));
		return true;
	}
	
	private static void farmTick(final Player player, final Monster target)
	{
		if (player == null || !player.isOnline() || player.isDead())
		{
			cancelAndRelease(player);
			return;
		}
		
		if (target == null || target.isDead() || player.getTarget() == null || (target._inEventTvT && TvT.is_started()) || (target._inEventCTF && CTF.is_started()))
		{
			player.stopMove(null);
			player.setTarget(null);
			scheduleNext(player, () -> findAndEngage(player, Mode.FARM), PhantomClassProfile.humanDelay(450, 950));
			return;
		}
		
		if (!(player instanceof PhantomOld))
			return;
		
		final PhantomOld phantom = (PhantomOld) player;
		final int delay = PhantomClassProfile.executeCombatTick(phantom, target);
		if (delay > 0)
		{
			if (target.isDead() || phantom.getTarget() == null)
				scheduleNext(phantom, () -> findAndEngage(phantom, Mode.FARM), delay);
			else
				scheduleNext(phantom, () -> farmTick(phantom, target), delay);
		}
	}
}
