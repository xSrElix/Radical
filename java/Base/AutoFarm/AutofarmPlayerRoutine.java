package Base.AutoFarm;

import com.l2jmega.Config;
import com.l2jmega.commons.concurrent.ThreadPool;
import com.l2jmega.commons.math.MathUtil;
import com.l2jmega.commons.random.Rnd;
import com.l2jmega.gameserver.geoengine.GeoEngine;
import com.l2jmega.gameserver.handler.IItemHandler;
import com.l2jmega.gameserver.handler.ItemHandler;
import com.l2jmega.gameserver.handler.voicedcommandhandlers.VoicedAutoFarm;
import com.l2jmega.gameserver.model.L2ShortCut;
import com.l2jmega.gameserver.model.L2Skill;
import com.l2jmega.gameserver.model.WorldObject;
import com.l2jmega.gameserver.model.WorldRegion;
import com.l2jmega.gameserver.model.actor.Creature;
import com.l2jmega.gameserver.model.actor.Summon;
import com.l2jmega.gameserver.model.actor.ai.CtrlEvent;
import com.l2jmega.gameserver.model.actor.ai.CtrlIntention;
import com.l2jmega.gameserver.model.actor.ai.NextAction;
import com.l2jmega.gameserver.model.actor.instance.Chest;
import com.l2jmega.gameserver.model.actor.instance.Monster;
import com.l2jmega.gameserver.model.actor.instance.Pet;
import com.l2jmega.gameserver.model.actor.instance.Player;
import com.l2jmega.gameserver.model.item.instance.ItemInstance;
import com.l2jmega.gameserver.network.SystemMessageId;
import com.l2jmega.gameserver.network.serverpackets.ActionFailed;
import com.l2jmega.gameserver.network.serverpackets.ExShowScreenMessage;
import com.l2jmega.gameserver.network.serverpackets.ExShowScreenMessage.SMPOS;
import com.l2jmega.gameserver.network.serverpackets.SystemMessage;
import com.l2jmega.gameserver.templates.skills.L2SkillType;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ScheduledFuture;
import java.util.function.Function;

public class AutofarmPlayerRoutine
{
	private static final int[] SUMMON_ATTACK_SKILLS =
	{
		4261, 4068, 4137, 4260, 4708, 4709, 4710, 4712, 5135, 5138, 5141, 5442, 5444, 6095, 6096, 6041, 6044
	};

	private final Player player;
	private ScheduledFuture<?> _task;
	private Creature committedTarget = null;

	public AutofarmPlayerRoutine(Player player)
	{
		this.player = player;
		if (player.getAutofarmRoutine() != this)
			player.setAutofarmRoutine(this);
	}

	public synchronized void start()
	{
		if (_task == null)
		{
			_task = ThreadPool.scheduleAtFixedRate(this::executeRoutine, 450, 450);

			if (player.isOnline())
			{
				player.sendPacket(new ExShowScreenMessage("Auto Farming Actived...", 5 * 1000, SMPOS.TOP_CENTER, false));
				player.sendPacket(new SystemMessage(SystemMessageId.AUTO_FARM_ACTIVATED));
			}
		}
	}

	public synchronized void stop()
	{
		if (_task != null)
		{
			_task.cancel(false);
			_task = null;
		}

		committedTarget = null;

		if (player.isOnline())
		{
			player.sendPacket(new ExShowScreenMessage("Auto Farming Deactivated...", 5 * 1000, SMPOS.TOP_CENTER, false));
			player.sendPacket(new SystemMessage(SystemMessageId.AUTO_FARM_DESACTIVATED));
		}
	}

	public void executeRoutine()
	{
		if (!player.isOnline() && !player.isInOfflineMode())
		{
			stop();
			return;
		}

		if (player.isNoBuffProtected() && player.getAllEffects().length <= 8)
		{
			player.sendMessage("You don't have buffs to use autofarm.");
			player.broadcastUserInfo();
			stop();
			player.setAutoFarm(false);
			VoicedAutoFarm.showAutoFarm(player);
			return;
		}

		calculatePotions();
		checkSpoil();
		targetEligibleCreature();
		if (player.isMageClass())
		{
			useAppropriateSpell();
		}
		else
		{
			if (shotcutsContainAttack())
				attack();
			useAppropriateSpell();
		}
		checkSpoil();
	}

	private void attack()
	{
		if (shotcutsContainAttack())
			physicalAttack();
	}

	private void useAppropriateSpell()
	{
		L2Skill chanceSkill = nextAvailableSkill(AutofarmConstants.chanceSlots, AutofarmSpellType.Chance);
		if (chanceSkill != null)
		{
			useMagicSkill(chanceSkill, false);
			return;
		}

		L2Skill lowLifeSkill = nextAvailableSkill(AutofarmConstants.lowLifeSlots, AutofarmSpellType.LowLife);
		if (lowLifeSkill != null)
		{
			useMagicSkill(lowLifeSkill, true);
			return;
		}

		L2Skill attackSkill = nextAvailableSkill(AutofarmConstants.attackSlots, AutofarmSpellType.Attack);
		if (attackSkill != null)
		{
			useMagicSkill(attackSkill, false);
			return;
		}
	}

	public L2Skill nextAvailableSkill(List<Integer> slots, AutofarmSpellType spellType)
	{
		final int page = player.getPage();
		for (L2ShortCut shortcut : player.getAllShortCuts())
		{
			if (shortcut.getPage() != page || shortcut.getType() != L2ShortCut.TYPE_SKILL || !slots.contains(shortcut.getSlot()))
				continue;

			final int skillId = shortcut.getId();
			L2Skill skill = player.getSkill(skillId);
			if (skill == null)
				continue;

			if (skill.getSkillType() == L2SkillType.SIGNET || skill.getSkillType() == L2SkillType.SIGNET_CASTTIME)
				continue;

			if (!player.checkDoCastConditions(skill))
				continue;

			if (isSpoil(skillId))
			{
				if (monsterIsAlreadySpoiled())
					continue;
				return skill;
			}

			if (spellType == AutofarmSpellType.Chance && getMonsterTarget() != null)
			{
				if (getMonsterTarget().getFirstEffect(skillId) == null)
					return skill;
				continue;
			}

			if (spellType == AutofarmSpellType.LowLife && getHpPercentage() > player.getHealPercent())
				break;

			return skill;
		}

		return null;
	}

	private void checkSpoil()
	{
		if (canBeSweepedByMe() && getMonsterTarget().isDead())
		{
			L2Skill sweeper = player.getSkill(42);
			if (sweeper == null)
				return;

			useMagicSkill(sweeper, false);
		}
	}

	private double getHpPercentage()
	{
		return player.getCurrentHp() * 100.0d / player.getMaxHp();
	}

	private double percentageMpIsLessThan()
	{
		return player.getCurrentMp() * 100.0d / player.getMaxMp();
	}

	private double percentageHpIsLessThan()
	{
		return player.getCurrentHp() * 100.0d / player.getMaxHp();
	}

	private boolean shotcutsContainAttack()
	{
		final int page = player.getPage();
		final boolean summonAttack = player.isSummonAttack();
		for (L2ShortCut shortcut : player.getAllShortCuts())
		{
			if (shortcut.getPage() == page && shortcut.getType() == L2ShortCut.TYPE_ACTION && (shortcut.getId() == 2 || (summonAttack && shortcut.getId() == 22)))
				return true;
		}
		return false;
	}

	private boolean monsterIsAlreadySpoiled()
	{
		return getMonsterTarget() != null && getMonsterTarget().getSpoilerId() != 0;
	}

	private static boolean isSpoil(Integer skillId)
	{
		return skillId == 254 || skillId == 302;
	}

	private boolean canBeSweepedByMe()
	{
		return getMonsterTarget() != null && getMonsterTarget().isDead() && getMonsterTarget().getSpoilerId() == player.getObjectId();
	}

	private void castSpellWithAppropriateTarget(L2Skill skill, Boolean forceOnSelf)
	{
		if (forceOnSelf)
		{
			WorldObject oldTarget = player.getTarget();
			player.setTarget(player);
			player.useMagic(skill, false, false);
			player.setTarget(oldTarget);
			return;
		}

		player.useMagic(skill, false, false);
	}

	private void physicalAttack()
	{
		if (!(player.getTarget() instanceof Monster))
			return;

		final Monster target = (Monster) player.getTarget();
		final boolean canSee = GeoEngine.getInstance().canSeeTarget(player, target);

		if (!player.isMageClass())
		{
			if (target.isAutoAttackable(player) && canSee)
			{
				player.getAI().setIntention(CtrlIntention.ATTACK, target);
				player.onActionRequest();
				triggerSummonAttack(target);
			}
			else if (target.isAutoAttackable(player) && canSee)
			{
				player.getAI().setIntention(CtrlIntention.FOLLOW, target);
			}
		}
		else
		{
			triggerSummonAttack(target);
		}
	}

	private void triggerSummonAttack(Monster target)
	{
		if (!player.isSummonAttack() || player.getPet() == null)
			return;

		final Summon activeSummon = player.getPet();
		final int npcId = activeSummon.getNpcId();
		if ((npcId >= 14702 && npcId <= 14798) || (npcId >= 14839 && npcId <= 14869))
			return;

		activeSummon.setTarget(target);
		activeSummon.getAI().setIntention(CtrlIntention.ATTACK, target);

		if (Rnd.get(100) < player.getSummonSkillPercent())
		{
			for (int skillId : SUMMON_ATTACK_SKILLS)
			{
				useMagicSkillBySummon(skillId, target);
			}
		}
	}

	public void targetEligibleCreature()
	{
		if (player.getTarget() == null)
		{
			selectNewTarget();
			return;
		}

		if (committedTarget != null)
		{
			final boolean canSee = GeoEngine.getInstance().canSeeTarget(player, committedTarget);
			if (!committedTarget.isDead() && canSee)
			{
				attack();
				return;
			}
			else if (!canSee)
			{
				committedTarget = null;
				selectNewTarget();
				return;
			}
			player.getAI().setIntention(CtrlIntention.FOLLOW, committedTarget);
			committedTarget = null;
			player.setTarget(null);
		}

		if (committedTarget instanceof Summon)
			return;

		selectNewTarget();
	}

	private void selectNewTarget()
	{
		final WorldRegion region = player.getRegion();
		if (region == null)
			return;

		final int radius = player.getRadius();
		final boolean antiKs = player.isAntiKsProtected();
		final Summon pet = player.getPet();
		final List<Monster> candidates = new ArrayList<>();

		for (WorldRegion reg : region.getSurroundingRegions())
		{
			for (WorldObject obj : reg.getObjects())
			{
				if (!(obj instanceof Monster))
					continue;

				final Monster mob = (Monster) obj;
				if (mob.isDead() || mob.isRaid() || mob.isRaidMinion() || mob instanceof Chest)
					continue;

				if ("NpcProtector".equalsIgnoreCase(mob.getTemplate().getType()) || player.ignoredMonsterContain(mob.getNpcId()))
					continue;

				if (antiKs && mob.getTarget() != null && mob.getTarget() != player && mob.getTarget() != pet)
					continue;

				if (!MathUtil.checkIfInRange(radius, player, mob, true))
					continue;

				candidates.add(mob);
			}
		}

		if (candidates.isEmpty())
			return;

		candidates.sort((o1, o2) -> Double.compare(player.getDistanceSq(o1), player.getDistanceSq(o2)));

		for (Monster mob : candidates)
		{
if (GeoEngine.getInstance().canMoveToTarget(player.getX(), player.getY(), player.getZ(), mob.getX(), mob.getY(), mob.getZ()))
{
committedTarget = mob;
player.setTarget(mob);
return;
}
}
}
public final static List getKnownMonstersInRadius(Player player, int radius, Function<Monster, Boolean> condition)
{
final WorldRegion region = player.getRegion();
if (region == null)
return Collections.emptyList();
final List result = new ArrayList<>();
for (WorldRegion reg : region.getSurroundingRegions())
{
for (WorldObject obj : reg.getObjects())
{
if (!(obj instanceof Monster) || !MathUtil.checkIfInRange(radius, player, obj, true) || !condition.apply((Monster) obj))
continue;
result.add((Monster) obj);
}
}
return result;
}
public Monster getMonsterTarget()
{
if (!(player.getTarget() instanceof Monster))
return null;
return (Monster) player.getTarget();
}
private void useMagicSkill(L2Skill skill, Boolean forceOnSelf)
{
if (skill.getSkillType() == L2SkillType.RECALL && !Config.KARMA_PLAYER_CAN_TELEPORT && player.getKarma() > 0)
{
player.sendPacket(ActionFailed.STATIC_PACKET);
return;
}
if (skill.isToggle() && player.isMounted())
{
player.sendPacket(ActionFailed.STATIC_PACKET);
return;
}
if (player.isOutOfControl())
{
player.sendPacket(ActionFailed.STATIC_PACKET);
return;
}
if (player.isAttackingNow())
player.getAI().setNextAction(new NextAction(CtrlEvent.EVT_READY_TO_ACT, CtrlIntention.CAST, () -> castSpellWithAppropriateTarget(skill, forceOnSelf)));
else
castSpellWithAppropriateTarget(skill, forceOnSelf);
}
private boolean useMagicSkillBySummon(int skillId, WorldObject target)
{
if (player == null || player.isInStoreMode())
return false;
final Summon activeSummon = player.getPet();
if (activeSummon == null)
return false;
if (activeSummon instanceof Pet && activeSummon.getLevel() - player.getLevel() > 20)
{
player.sendPacket(SystemMessageId.PET_TOO_HIGH_TO_CONTROL);
return false;
}
if (activeSummon.isOutOfControl())
{
player.sendPacket(SystemMessageId.PET_REFUSING_ORDER);
return false;
}
final L2Skill skill = activeSummon.getSkill(skillId);
if (skill == null)
return false;
if (skill.isOffensive() && player == target)
return false;
activeSummon.setTarget(target);
return activeSummon.useMagic(skill, false, false);
}
private void calculatePotions()
{
if (percentageHpIsLessThan() < player.getHpPotionPercentage())
forceUseItem(1539);
if (percentageMpIsLessThan() < player.getMpPotionPercentage())
forceUseItem(728);
}
private void forceUseItem(int itemId)
{
final ItemInstance potion = player.getInventory().getItemByItemId(itemId);
if (potion == null)
return;
final IItemHandler handler = ItemHandler.getInstance().getItemHandler(potion.getEtcItem());
if (handler != null)
handler.useItem(player, potion, false);
}
}