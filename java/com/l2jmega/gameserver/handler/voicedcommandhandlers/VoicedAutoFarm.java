package com.l2jmega.gameserver.handler.voicedcommandhandlers;

import com.l2jmega.gameserver.handler.IVoicedCommandHandler;
import com.l2jmega.gameserver.model.WorldObject;
import com.l2jmega.gameserver.model.actor.instance.Monster;
import com.l2jmega.gameserver.model.actor.instance.Player;
import com.l2jmega.gameserver.model.olympiad.OlympiadManager;
import com.l2jmega.gameserver.network.SystemMessageId;
import com.l2jmega.gameserver.network.serverpackets.ExShowScreenMessage;
import com.l2jmega.gameserver.network.serverpackets.ExShowScreenMessage.SMPOS;
import com.l2jmega.gameserver.network.serverpackets.NpcHtmlMessage;
import com.l2jmega.gameserver.network.serverpackets.SystemMessage;

import java.util.StringTokenizer;

import com.l2jmega.commons.concurrent.ThreadPool;
import com.l2jmega.commons.lang.StringUtil;
import com.l2jmega.gameserver.instancemanager.bossInstancedEvent.BossEvent;
import com.l2jmega.gameserver.model.zone.ZoneId;

import Base.AutoFarm.AutofarmPlayerRoutine;





public class VoicedAutoFarm implements IVoicedCommandHandler 
{
    private final String[] VOICED_COMMANDS = 
    {
       "autofarm",
       "enableAutoFarm",
       "radiusAutoFarm",
       "pageAutoFarm",
       "enableBuffProtect",
       "healAutoFarm",
       "hpAutoFarm",
       "mpAutoFarm",
       "enableAntiKs",
       "enableSummonAttack",
       "summonSkillAutoFarm",
       "ignoreMonster",
       "activeMonster"
   };

    @Override
    public boolean useVoicedCommand(final String command, final Player activeChar, final String args)
   {
       final AutofarmPlayerRoutine bot = activeChar.getBot();
       
       if (command.startsWith("autofarm"))
       {
           showAutoFarm(activeChar);
           return true;
       }
       else if (command.startsWith("radiusAutoFarm"))
       {
           StringTokenizer st = new StringTokenizer(command, " ");
           st.nextToken();
           if (st.hasMoreTokens())
           {
               String param = st.nextToken();

               if (param.startsWith("inc_radius"))
               {
                   activeChar.setRadius(activeChar.getRadius() + 200);
                   showAutoFarm(activeChar);
               }
               else if (param.startsWith("dec_radius"))
               {
                   activeChar.setRadius(activeChar.getRadius() - 200);
                   showAutoFarm(activeChar);
               }
               ThreadPool.execute(activeChar::saveAutoFarmSettings);
           }
           return true;
       }
       else if (command.startsWith("pageAutoFarm"))
       {
           StringTokenizer st = new StringTokenizer(command, " ");
           st.nextToken();
           if (st.hasMoreTokens())
           {
               String param = st.nextToken();

               if (param.startsWith("inc_page"))
               {
                   activeChar.setPage(activeChar.getPage() + 1);
                   showAutoFarm(activeChar);
               }
               else if (param.startsWith("dec_page"))
               {
                   activeChar.setPage(activeChar.getPage() - 1);
                   showAutoFarm(activeChar);
               }
               ThreadPool.execute(activeChar::saveAutoFarmSettings);
           }
           return true;
       }
       else if (command.startsWith("healAutoFarm"))
       {
           StringTokenizer st = new StringTokenizer(command, " ");
           st.nextToken();
           if (st.hasMoreTokens())
           {
               String param = st.nextToken();

               if (param.startsWith("inc_heal"))
               {
                   activeChar.setHealPercent(activeChar.getHealPercent() + 10);
                   showAutoFarm(activeChar);
               }
               else if (param.startsWith("dec_heal"))
               {
                   activeChar.setHealPercent(activeChar.getHealPercent() - 10);
                   showAutoFarm(activeChar);
               }
               ThreadPool.execute(activeChar::saveAutoFarmSettings);
           }
           return true;
       }
       else if (command.startsWith("hpAutoFarm"))
       {
           StringTokenizer st = new StringTokenizer(command, " ");
           st.nextToken();
           if (st.hasMoreTokens())
           {
               String param = st.nextToken();

               if (param.contains("inc_hp_pot"))
               {
                   activeChar.setHpPotionPercentage(activeChar.getHpPotionPercentage() + 5);
                   showAutoFarm(activeChar);
               }
               else if (param.contains("dec_hp_pot"))
               {
                   activeChar.setHpPotionPercentage(activeChar.getHpPotionPercentage() - 5);
                   showAutoFarm(activeChar);
               }
               ThreadPool.execute(activeChar::saveAutoFarmSettings);
           }
           return true;
       }
       else if (command.startsWith("mpAutoFarm"))
       {
           StringTokenizer st = new StringTokenizer(command, " ");
           st.nextToken();
           if (st.hasMoreTokens())
           {
               String param = st.nextToken();

               if (param.contains("inc_mp_pot"))
               {
                   activeChar.setMpPotionPercentage(activeChar.getMpPotionPercentage() + 5);
                   showAutoFarm(activeChar);
               }
               else if (param.contains("dec_mp_pot"))
               {
                   activeChar.setMpPotionPercentage(activeChar.getMpPotionPercentage() - 5);
                   showAutoFarm(activeChar);
               }
               ThreadPool.execute(activeChar::saveAutoFarmSettings);
           }
           return true;
       }
       else if (command.startsWith("enableAutoFarm"))
       {
           if (activeChar.isAutoFarm())
           {
               bot.stop();
               activeChar.setAutoFarm(false);
           }
           else
           {
               if (activeChar.isDead()
                   || activeChar.isAlikeDead()
                   || activeChar.isInStoreMode()
                   || activeChar.isCrafting()
                   || activeChar.isProcessingTransaction()
                   || activeChar.isInOlympiadMode()
                   || activeChar.isAio()
                   || activeChar.isAioEterno()
                   || OlympiadManager.getInstance().isRegistered(activeChar)
                   || activeChar.isInJail()
                   || activeChar._inEventTvT
                   || activeChar._inEventCTF
                   || activeChar.isInLastHero()
                   || activeChar.isArenaProtection()
                   || activeChar.isInArenaEvent()
                   || BossEvent.getInstance().eventPlayers.contains(activeChar)
                   || activeChar.isInsideZone(ZoneId.PEACE)
                   || activeChar.isInsideZone(ZoneId.SIEGE)
                   || activeChar.isInsideZone(ZoneId.OLYMPIAD))
               {
                   activeChar.sendMessage("You cannot activate AutoFarm in your current state.");
                   return true;
               }
               bot.start();
               activeChar.setAutoFarm(true);
           }

           showAutoFarm(activeChar);
           return true;
       }
       else if (command.startsWith("enableBuffProtect"))
       {
           activeChar.setNoBuffProtection(!activeChar.isNoBuffProtected());
           showAutoFarm(activeChar);
           ThreadPool.execute(activeChar::saveAutoFarmSettings);
           return true;
       }
       else if (command.startsWith("enableAntiKs"))
       {
           activeChar.setAntiKsProtection(!activeChar.isAntiKsProtected());
           
           if (activeChar.isAntiKsProtected())
           {
               activeChar.sendPacket(new SystemMessage(SystemMessageId.ACTIVATE_RESPECT_HUNT));
               activeChar.sendPacket(new ExShowScreenMessage("Respct Hunt On", 3 * 1000, SMPOS.TOP_CENTER, false));
           }
           else
           {
               activeChar.sendPacket(new SystemMessage(SystemMessageId.DESACTIVATE_RESPECT_HUNT));
               activeChar.sendPacket(new ExShowScreenMessage("Respct Hunt Off", 3 * 1000, SMPOS.TOP_CENTER, false));
           }
           
           ThreadPool.execute(activeChar::saveAutoFarmSettings);
           showAutoFarm(activeChar);
           return true;
       }
       else if (command.startsWith("enableSummonAttack"))
       {
           activeChar.setSummonAttack(!activeChar.isSummonAttack());
           if (activeChar.isSummonAttack())
           {
               activeChar.sendPacket(new SystemMessage(SystemMessageId.ACTIVATE_SUMMON_ACTACK));
               activeChar.sendPacket(new ExShowScreenMessage("Auto Farm Summon Attack On", 3 * 1000, SMPOS.TOP_CENTER, false));
           }
           else
           {
               activeChar.sendPacket(new SystemMessage(SystemMessageId.DESACTIVATE_SUMMON_ACTACK));
               activeChar.sendPacket(new ExShowScreenMessage("Auto Farm Summon Attack Off", 3 * 1000, SMPOS.TOP_CENTER, false));
           }
           ThreadPool.execute(activeChar::saveAutoFarmSettings);
           showAutoFarm(activeChar);
           return true;
       }
       else if (command.startsWith("summonSkillAutoFarm"))
       {
           StringTokenizer st = new StringTokenizer(command, " ");
           st.nextToken();
           if (st.hasMoreTokens())
           {
               String param = st.nextToken();

               if (param.startsWith("inc_summonSkill"))
               {
                   activeChar.setSummonSkillPercent(activeChar.getSummonSkillPercent() + 10);
                   showAutoFarm(activeChar);
               }
               else if (param.startsWith("dec_summonSkill"))
               {
                   activeChar.setSummonSkillPercent(activeChar.getSummonSkillPercent() - 10);
                   showAutoFarm(activeChar);
               }
               ThreadPool.execute(activeChar::saveAutoFarmSettings);
           }
           return true;
       }
       else if (command.startsWith("ignoreMonster"))
       {
           WorldObject target = activeChar.getTarget();
           if (!(target instanceof Monster))
           {
               activeChar.sendMessage("Select a valid monster target.");
               return true;
           }
           
           int monsterId = ((Monster) target).getNpcId();
           activeChar.ignoredMonster(monsterId);
           ThreadPool.execute(activeChar::saveAutoFarmSettings);
           activeChar.sendMessage(target.getName() + " has been added to the ignore list.");
           return true;
       }
       else if (command.startsWith("activeMonster"))
       {
           WorldObject target = activeChar.getTarget();
           if (!(target instanceof Monster))
           {
               activeChar.sendMessage("Select a valid monster target.");
               return true;
           }
           
           int monsterId = ((Monster) target).getNpcId();
           activeChar.activeMonster(monsterId);
           ThreadPool.execute(activeChar::saveAutoFarmSettings);
           activeChar.sendMessage(target.getName() + " has been removed from the ignore list.");
           return true;
       }
       
        return false;
    }
   
   private static final String ACTIVED = "<font color=00FF00>STARTED</font>";
   private static final String DESATIVED = "<font color=FF0000>STOPPED</font>";
   private static final String STOP = "STOP";
   private static final String START = "START";
   
   public static void showAutoFarm(Player activeChar)
   {
       NpcHtmlMessage html = new NpcHtmlMessage(0);
       html.setFile("data/html/mods/menu/AutoFarm.htm"); 
       html.replace("%player%", activeChar.getName());
       html.replace("%page%", StringUtil.formatNumber(activeChar.getPage() + 1));
       html.replace("%heal%", StringUtil.formatNumber(activeChar.getHealPercent()));
       html.replace("%radius%", StringUtil.formatNumber(activeChar.getRadius()));
       html.replace("%summonSkill%", StringUtil.formatNumber(activeChar.getSummonSkillPercent()));
       html.replace("%hpPotion%", StringUtil.formatNumber(activeChar.getHpPotionPercentage()));
       html.replace("%mpPotion%", StringUtil.formatNumber(activeChar.getMpPotionPercentage()));
       html.replace("%noBuff%", activeChar.isNoBuffProtected() ? "back=L2UI.CheckBox_checked fore=L2UI.CheckBox_checked" : "back=L2UI.CheckBox fore=L2UI.CheckBox");
       html.replace("%summonAtk%", activeChar.isSummonAttack() ? "back=L2UI.CheckBox_checked fore=L2UI.CheckBox_checked" : "back=L2UI.CheckBox fore=L2UI.CheckBox");
       html.replace("%antiKs%", activeChar.isAntiKsProtected() ? "back=L2UI.CheckBox_checked fore=L2UI.CheckBox_checked" : "back=L2UI.CheckBox fore=L2UI.CheckBox");
       html.replace("%autofarm%", activeChar.isAutoFarm() ? ACTIVED : DESATIVED);
       html.replace("%button%", activeChar.isAutoFarm() ? STOP : START);
       activeChar.sendPacket(html);
   }

    @Override
    public String[] getVoicedCommandList() 
    {
        return VOICED_COMMANDS;
    }
}