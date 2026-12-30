package phantom;

import java.util.concurrent.ScheduledFuture;
import java.util.logging.Level;

import com.l2jmega.commons.concurrent.ThreadPool;

import com.l2jmega.gameserver.data.SkillTable.FrequentSkill;
import com.l2jmega.gameserver.data.xml.AdminData;
import com.l2jmega.gameserver.instancemanager.CursedWeaponsManager;
import com.l2jmega.gameserver.model.L2Effect;
import com.l2jmega.gameserver.model.L2Party.MessageType;
import com.l2jmega.gameserver.model.World;
import com.l2jmega.gameserver.model.WorldObject;
import com.l2jmega.gameserver.model.actor.Creature;
import com.l2jmega.gameserver.model.actor.appearance.PcAppearance;
import com.l2jmega.gameserver.model.actor.instance.Player;
import com.l2jmega.gameserver.model.actor.instance.StaticObject;
import com.l2jmega.gameserver.model.actor.template.PlayerTemplate;
import com.l2jmega.gameserver.model.location.Location;
import com.l2jmega.gameserver.model.olympiad.OlympiadManager;
import com.l2jmega.gameserver.model.pledge.ClanMember;
import com.l2jmega.gameserver.network.serverpackets.PledgeShowMemberListUpdate;

/**
 * @author Elfocrash
 */
public class PhantomOld extends Player
{
	private ScheduledFuture<?> _aiTask;
	private int _stuckCount = 0;
	private int _lastMoveX = 0;
	private int _lastMoveY = 0;
	private long _lastCpPotion = 0L;
	private long _lastHpPotion = 0L;
	private long _lastMpPotion = 0L;
	private long _lastCombatBuffCheck = 0L;
	private long _lastServitorHeal = 0L;
	private Player _lastAttacker;
	private long _lastAttackerTime = 0L;
	private int _trackedTargetId = 0;
	private long _nextTargetSwitchTime = 0L;
	private int _lastOpenerTargetId = 0;
	private long _lastOpenerTime = 0L;
	
	public synchronized void scheduleAiTask(Runnable task, long delayMs)
	{
		if (!isOnline())
			return;
		if (_aiTask != null && !_aiTask.isDone())
			_aiTask.cancel(false);
		_aiTask = ThreadPool.schedule(task, delayMs);
	}
	
	public synchronized void cancelAiTask()
	{
		if (_aiTask != null)
		{
			_aiTask.cancel(false);
			_aiTask = null;
		}
	}
	
	public boolean updateAndCheckStuck()
	{
		if (getX() == _lastMoveX && getY() == _lastMoveY)
		{
			_stuckCount++;
			if (_stuckCount >= 3)
			{
				_stuckCount = 0;
				return true;
			}
			return false;
		}
		_lastMoveX = getX();
		_lastMoveY = getY();
		_stuckCount = 0;
		return false;
	}
	
	public long getLastCpPotion()
	{
		return _lastCpPotion;
	}
	
	public void setLastCpPotion(long time)
	{
		_lastCpPotion = time;
	}
	
	public long getLastHpPotion()
	{
		return _lastHpPotion;
	}
	
	public void setLastHpPotion(long time)
	{
		_lastHpPotion = time;
	}
	
	public long getLastMpPotion()
	{
		return _lastMpPotion;
	}
	
	public void setLastMpPotion(long time)
	{
		_lastMpPotion = time;
	}
	
	public long getLastCombatBuffCheck()
	{
		return _lastCombatBuffCheck;
	}
	
	public void setLastCombatBuffCheck(long time)
	{
		_lastCombatBuffCheck = time;
	}
	
	public long getLastServitorHeal()
	{
		return _lastServitorHeal;
	}
	
	public void setLastServitorHeal(long time)
	{
		_lastServitorHeal = time;
	}
	
	public Player getLastAttacker()
	{
		return _lastAttacker;
	}
	
	public long getLastAttackerTime()
	{
		return _lastAttackerTime;
	}
	
	public int getTrackedTargetId()
	{
		return _trackedTargetId;
	}
	
	public void setTrackedTargetId(int targetId)
	{
		_trackedTargetId = targetId;
	}
	
	public long getNextTargetSwitchTime()
	{
		return _nextTargetSwitchTime;
	}
	
	public void setNextTargetSwitchTime(long time)
	{
		_nextTargetSwitchTime = time;
	}
	
	public int getLastOpenerTargetId()
	{
		return _lastOpenerTargetId;
	}
	
	public long getLastOpenerTime()
	{
		return _lastOpenerTime;
	}
	
	public void recordOpenerAttempt(int targetId, long time)
	{
		_lastOpenerTargetId = targetId;
		_lastOpenerTime = time;
	}
	
	@Override
	public void reduceCurrentHp(double i, Creature attacker, com.l2jmega.gameserver.model.L2Skill skill)
	{
		if (attacker instanceof Player && attacker != this)
		{
			_lastAttacker = (Player) attacker;
			_lastAttackerTime = System.currentTimeMillis();
		}
		super.reduceCurrentHp(i, attacker, skill);
	}
	
	protected PhantomOld(int objectId)
	{
		super(objectId);
	}
	
	public PhantomOld(int objectId, PlayerTemplate template, String accountName, PcAppearance app)
	{
		super(objectId, template, accountName, app);
	}
	
	public synchronized void despawnPlayer()
	{
		try
		{
			// Put the online status to false
			setOnlineStatus(false, true);
			
			// Cancel any scheduled phantom AI task
			cancelAiTask();
			
			// Release Anti-Zerg target counter entry & ecosystem managers
			PhantomClassProfile.releaseTarget(this);
			PhantomPartyManager.getInstance().onPhantomDespawn(this);
			PhantomClanManager.getInstance().onPhantomDespawn(this);
			PhantomSiegeManager.getInstance().onPhantomDespawn(this);
			PhantomGrandBossManager.getInstance().onPhantomDespawn(this);
			PhantomEventBridge.getInstance().onPhantomDespawn(this);
			
			// abort cast & attack and remove the target. Cancels movement aswell.
			abortAttack();
			abortCast();
			stopMove(null);
			setTarget(null);
			
			removeMeFromPartyMatch();
			
			if (isFlying())
				removeSkill(FrequentSkill.WYVERN_BREATH.getSkill().getId(), false);
			
			// Stop all scheduled tasks
			stopAllTimers();
			
			// Cancel the cast of eventual fusion skill users on this target.
			for (Creature character : getKnownType(Creature.class))
				if (character.getFusionSkill() != null && character.getFusionSkill().getTarget() == this)
					character.abortCast();
			
			// Stop signets & toggles effects.
			for (L2Effect effect : getAllEffects())
			{
				if (effect.getSkill().isToggle())
				{
					effect.exit();
					continue;
				}
				
				switch (effect.getEffectType())
				{
					case SIGNET_GROUND:
					case SIGNET_EFFECT:
						effect.exit();
						break;
					default:
						break;
				}
			}
			
			// Remove the Player from the world
			decayMe();
			
			// If a party is in progress, leave it
			if (getParty() != null)
				getParty().removePartyMember(this, MessageType.Disconnected);
			
			// If the Player has Pet, unsummon it
			if (getPet() != null)
				getPet().unSummon(this);
			
			// Handle removal from olympiad game
			if (OlympiadManager.getInstance().isRegistered(this) || getOlympiadGameId() != -1)
				OlympiadManager.getInstance().removeDisconnectedCompetitor(this);
			
			// set the status for pledge member list to OFFLINE
			if (getClan() != null)
			{
				ClanMember clanMember = getClan().getClanMember(getObjectId());
				if (clanMember != null)
					clanMember.setPlayerInstance(null);
			}
			
			// deals with sudden exit in the middle of transaction
			if (getActiveRequester() != null)
			{
				setActiveRequester(null);
				cancelActiveTrade();
			}
			
			// If the Player is a GM, remove it from the GM List
			if (isGM())
				AdminData.getInstance().deleteGm(this);
			
			// Check if the Player is in observer mode to set its position to its position before entering in observer mode
			if (isInObserverMode())
				setXYZInvisible(getSavedLocation());
			
			// Oust player from boat
			if (getVehicle() != null)
				getVehicle().oustPlayer(this, true, Location.DUMMY_LOC);
			
			// Update inventory and remove them from the world
			getInventory().deleteMe();
			
			// Update warehouse and remove them from the world
			clearWarehouse();
			
			// Update freight and remove them from the world
			clearFreight();
			clearDepositedFreight();
			
			if (isCursedWeaponEquipped())
				CursedWeaponsManager.getInstance().getCursedWeapon(getCursedWeaponEquippedId()).setPlayer(null);
			
			if (getClanId() > 0)
				getClan().broadcastToOtherOnlineMembers(new PledgeShowMemberListUpdate(this), this);
			
			if (isSeated())
			{
				final WorldObject object = World.getInstance().getObject(_throneId);
				if (object instanceof StaticObject)
					((StaticObject) object).setBusy(false);
			}
			
			World.getInstance().removePlayer(this); // force remove in case of crash during teleport
			
			// friends & blocklist update
			notifyFriends(false);
			getBlockList().playerLogout();
		}
		catch (Exception e)
		{
			_log.log(Level.WARNING, "Exception on deleteMe()" + e.getMessage(), e);
		}
	}
	
	public void heal()
	{
		setCurrentCp(getMaxCp());
		setCurrentHp(getMaxHp());
		setCurrentMp(getMaxMp());
	}
}
