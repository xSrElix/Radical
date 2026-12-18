package com.l2jmega.gameserver.network.clientpackets;

import com.l2jmega.Config;
import com.l2jmega.L2DatabaseFactory;
import com.l2jmega.events.CTF;
import com.l2jmega.events.TvT;
import com.l2jmega.gameserver.BalancerEdit;
import com.l2jmega.gameserver.communitybbs.CommunityBoard;
import com.l2jmega.gameserver.data.PlayerNameTable;
import com.l2jmega.gameserver.data.sql.ClanTable;
import com.l2jmega.gameserver.data.xml.AdminData;
import com.l2jmega.gameserver.donationmanager.DonationManager;
import com.l2jmega.gameserver.handler.AdminCommandHandler;
import com.l2jmega.gameserver.handler.IAdminCommandHandler;
import com.l2jmega.gameserver.handler.IVoicedCommandHandler;
import com.l2jmega.gameserver.handler.VoicedCommandHandler;
import com.l2jmega.gameserver.handler.admincommandhandlers.AdminBalancer;
import com.l2jmega.gameserver.handler.admincommandhandlers.AdminEditChar;
import com.l2jmega.gameserver.instancemanager.VoteZone;
import com.l2jmega.gameserver.model.L2Skill;
import com.l2jmega.gameserver.model.World;
import com.l2jmega.gameserver.model.WorldObject;
import com.l2jmega.gameserver.model.actor.Npc;
import com.l2jmega.gameserver.model.actor.instance.Gatekeeper;
import com.l2jmega.gameserver.model.actor.instance.OlympiadManagerNpc;
import com.l2jmega.gameserver.model.actor.instance.Player;
import com.l2jmega.gameserver.model.base.Sex;
import com.l2jmega.gameserver.model.entity.Hero;
import com.l2jmega.gameserver.model.olympiad.Olympiad;
import com.l2jmega.gameserver.model.olympiad.OlympiadManager;
import com.l2jmega.gameserver.model.pledge.Clan;
import com.l2jmega.gameserver.network.FloodProtectors;
import com.l2jmega.gameserver.network.FloodProtectors.Action;
import com.l2jmega.gameserver.network.SystemMessageId;
import com.l2jmega.gameserver.network.serverpackets.ActionFailed;
import com.l2jmega.gameserver.network.serverpackets.CreatureSay;
import com.l2jmega.gameserver.network.serverpackets.ExShowScreenMessage;
import com.l2jmega.gameserver.network.serverpackets.ExShowScreenMessage.SMPOS;
import com.l2jmega.gameserver.network.serverpackets.HennaInfo;
import com.l2jmega.gameserver.network.serverpackets.NpcHtmlMessage;
import com.l2jmega.gameserver.network.serverpackets.PlaySound;
import com.l2jmega.gameserver.network.serverpackets.SystemMessage;
import com.l2jmega.gameserver.templates.StatsSet;
import com.l2jmega.gameserver.util.ChangeAllyNameLog;
import com.l2jmega.gameserver.util.ChangeClanNameLog;
import com.l2jmega.gameserver.util.ChangeNameLog;

import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.text.SimpleDateFormat;
import java.util.Map;
import java.util.Set;
import java.util.StringTokenizer;
import java.util.logging.Level;
import java.util.logging.Logger;

import com.l2jmega.commons.concurrent.ThreadPool;
import com.l2jmega.commons.lang.StringUtil;
import com.l2jmega.commons.random.Rnd;
import Base.AutoFarm.AutofarmPlayerRoutine;

public final class RequestBypassToServer extends L2GameClientPacket
{
	private static final Logger GMAUDIT_LOG = Logger.getLogger("gmaudit");
	
	private static final Set<String> VALID_BALANCE_STATS = Set.of("patk", "matk", "pdef", "mdef", "acc", "ev", "patksp", "matksp", "hp", "mp");
	
	private static final Map<String, Integer> CLASS_CHANGE_TARGETS = Map.ofEntries(
		Map.entry("Duelist", 88),
		Map.entry("DreadNought", 89),
		Map.entry("Phoenix_Knight", 90),
		Map.entry("Hell_Knight", 91),
		Map.entry("Sagittarius", 92),
		Map.entry("Adventurer", 93),
		Map.entry("Archmage", 94),
		Map.entry("Soultaker", 95),
		Map.entry("Arcana_Lord", 96),
		Map.entry("Cardinal", 97),
		Map.entry("Hierophant", 98),
		Map.entry("Eva_Templar", 99),
		Map.entry("Sword_Muse", 100),
		Map.entry("Wind_Rider", 101),
		Map.entry("Moonli_Sentinel", 102),
		Map.entry("Mystic_Muse", 103),
		Map.entry("Elemental_Master", 104),
		Map.entry("Eva_Saint", 105),
		Map.entry("Shillien_Templar", 106),
		Map.entry("Spectral_Dancer", 107),
		Map.entry("Ghost_Hunter", 108),
		Map.entry("Ghost_Sentinel", 109),
		Map.entry("Storm_Screamer", 110),
		Map.entry("Spectral_Master", 111),
		Map.entry("Shillen_Saint", 112),
		Map.entry("Titan", 113),
		Map.entry("Grand_Khauatari", 114),
		Map.entry("Dominator", 115),
		Map.entry("Doomcryer", 116),
		Map.entry("Fortune_Seeker", 117),
		Map.entry("Maestro", 118));
	
	private String _command;
	
	@Override
	protected void readImpl()
	{
		_command = readS();
	}
	
	static SimpleDateFormat sdf = new SimpleDateFormat("HH:mm");
	
	@Override
	protected void runImpl()
	{
		if (!FloodProtectors.performAction(getClient(), Action.SERVER_BYPASS))
			return;
		
		final Player activeChar = getClient().getActiveChar();
		if (activeChar == null)
			return;
		
		final AutofarmPlayerRoutine bot = activeChar.getBot();
		
		if (_command == null || _command.isEmpty())
		{
			_log.info(activeChar.getName() + " sent an empty requestBypass packet.");
			activeChar.logout();
			return;
		}
		
		try
		{
			if (_command.startsWith("admin_"))
			{
				String command = _command.split(" ")[0];
				
				IAdminCommandHandler ach = AdminCommandHandler.getInstance().getAdminCommandHandler(command);
				if (ach == null)
				{
					if (activeChar.isGM())
						activeChar.sendMessage("The command " + command.substring(6) + " doesn't exist.");
					
					_log.warning("No handler registered for admin command '" + command + "'");
					return;
				}
				
				if (!AdminData.getInstance().hasAccess(command, activeChar.getAccessLevel()))
				{
					activeChar.sendMessage("You don't have the access rights to use this command.");
					_log.warning(activeChar.getName() + " tried to use admin command " + command + " without proper Access Level.");
					return;
				}
				
				if (Config.GMAUDIT)
					GMAUDIT_LOG.info(activeChar.getName() + " [" + activeChar.getObjectId() + "] used '" + _command + "' command on: " + ((activeChar.getTarget() != null) ? activeChar.getTarget().getName() : "none"));
				
				ach.useAdminCommand(_command, activeChar);
			}
			
			else if (_command.startsWith("_infosettings"))
				           {
				               showAutoFarm(activeChar);
				           }
				
				           
				           
				           else if (_command.startsWith("_autofarm"))
				           {
				               if (activeChar.isAutoFarm())
				               {
				                   bot.stop();
				                   activeChar.setAutoFarm(false);
				               }
				               else
				               {
				                   bot.start();
				                   activeChar.setAutoFarm(true);
				               }
				               
				           }
				           
				           else if (_command.startsWith("_pageAutoFarm"))
				           {
				               StringTokenizer st = new StringTokenizer(_command, " ");
				               st.nextToken();
				               try
				               {
				                   String param = st.nextToken();
				                   
				                   if (param.startsWith("inc_page") || param.startsWith("dec_page"))
				                   {
				                       int newPage;
				                       
				                       if (param.startsWith("inc_page"))
				                       {
				                           newPage = activeChar.getPage() + 1;
				                       }
				                       else
				                       {
				                           newPage = activeChar.getPage() - 1;
				                       }
				                       
				                       if (newPage >= 0 && newPage <= 9)
				                       {
				                           String[] pageStrings =
				                           {
				                               "F1",
				                               "F2",
				                               "F3",
				                               "F4",
				                               "F5",
				                               "F6",
				                               "F7",
				                               "F8",
				                               "F9",
				                               "F10"
				                           };
				                           
				                           activeChar.setPage(newPage);
				                           activeChar.sendPacket(new ExShowScreenMessage("Auto Farm Skill Bar " + pageStrings[newPage], 3 * 1000, SMPOS.TOP_CENTER, false));
				                           activeChar.saveAutoFarmSettings();
				                           
				                       }
				                       
				                   }
				                   
				               }
				               catch (Exception e)
				               {
				                   e.printStackTrace();
				               }
				           }
				           else if (_command.startsWith("_enableBuffProtect"))
				           {
				               activeChar.setNoBuffProtection(!activeChar.isNoBuffProtected());
				               if (activeChar.isNoBuffProtected())
				               {
				                   activeChar.sendPacket(new ExShowScreenMessage("Auto Farm Buff Protect On", 3 * 1000, SMPOS.TOP_CENTER, false));
				               }
				               else
				               {
				                   activeChar.sendPacket(new ExShowScreenMessage("Auto Farm Buff Protect Off", 3 * 1000, SMPOS.TOP_CENTER, false));
				               }
				               activeChar.saveAutoFarmSettings();
				           }
				           else if (_command.startsWith("_enableSummonAttack"))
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
				               activeChar.saveAutoFarmSettings();
				           }
				           
				           
				
			else if (_command.startsWith("voiced_"))
			{
				String command = _command.split(" ")[0];
				 
				IVoicedCommandHandler ach = VoicedCommandHandler.getInstance().getHandler(_command.substring(7));
				
				if (ach == null)
				{
					activeChar.sendMessage("The command " + command.substring(7) + " does not exist!");
					_log.warning("No handler registered for command '" + _command + "'");
					return;
				}
				
				ach.useVoicedCommand(_command.substring(7), activeChar, null);
			}
			else if (_command.startsWith("player_help "))
			{
				playerHelp(activeChar, _command.substring(12));
			}
			else if (_command.startsWith("tele_tournament"))
			{
				if (activeChar.isOlympiadProtection() || !canUseServiceBypass(activeChar))
				{
					activeChar.sendMessage("You cannot do that right now.");
					return;
				}
				
				for (Gatekeeper knownChar : activeChar.getKnownTypeInRadius(Gatekeeper.class, 300))
				{
					if (knownChar != null)
					{
						activeChar.teleToLocation(Config.Tournament_locx + Rnd.get(-100, 100), Config.Tournament_locy + Rnd.get(-100, 100), Config.Tournament_locz, 0);
						activeChar.setTournamentTeleport(true);
						break;
					}
				}
			}
			else if (_command.startsWith("npc_"))
			{
				if (!activeChar.validateBypass(_command))
					return;
				
				int endOfId = _command.indexOf('_', 5);
				String id;
				if (endOfId > 0)
					id = _command.substring(4, endOfId);
				else
					id = _command.substring(4);
				
				try
				{
					final WorldObject object = World.getInstance().getObject(Integer.parseInt(id));
					if (object instanceof Npc && endOfId > 0 && ((Npc) object).canInteract(activeChar))
					{
						final String subCmd = _command.substring(endOfId + 1);
						if (subCmd.startsWith("tvt_player_join "))
						{
							final String teamName = subCmd.substring(16);
							
							if (TvT.is_joining())
								TvT.addPlayer(activeChar, teamName);
							else
								activeChar.sendMessage("The event is already started. You can not join now!");
						}
						else if (subCmd.startsWith("tvt_player_leave"))
						{
							if (TvT.is_joining())
								TvT.removePlayer(activeChar);
							else
								activeChar.sendMessage("The event is already started. You can not leave now!");
						}
						else if (subCmd.startsWith("tvt_watch"))
						{
							if (activeChar._inEventTvT)
								return;
							else if (TvT.is_teleport() || TvT.is_started())
							{
								activeChar.setEventObserver(true);
								activeChar.enterTvTObserverMode(Config.TVT_OBSERVER_X, Config.TVT_OBSERVER_Y, Config.TVT_OBSERVER_Z);
							}
							else
								activeChar.sendMessage("The event is Is offline.");
						}
						else if (subCmd.startsWith("ctf_watch"))
						{
							if (activeChar._inEventCTF)
								return;
							else if (CTF.is_teleport() || CTF.is_started())
							{
								activeChar.setEventObserver(true);
								activeChar.enterTvTObserverMode(Config.CTF_OBSERVER_X, Config.CTF_OBSERVER_Y, Config.CTF_OBSERVER_Z);
							}
							else
								activeChar.sendMessage("The event is Is offline.");
						}
						else if (subCmd.startsWith("ctf_player_join "))
						{
							final String teamName = subCmd.substring(16);
							
							if (CTF.is_joining())
								CTF.addPlayer(activeChar, teamName);
							else
								activeChar.sendMessage("The event is already started. You can not join now!");
						}
						else if (subCmd.startsWith("ctf_player_leave"))
						{
							if (CTF.is_joining())
								CTF.removePlayer(activeChar);
							else
								activeChar.sendMessage("The event is already started. You can not leave now!");
						}
						else
							((Npc) object).onBypassFeedback(activeChar, subCmd);
					}
					
					activeChar.sendPacket(ActionFailed.STATIC_PACKET);
				}
				catch (NumberFormatException nfe)
				{
				}
			}
			else if (_command.startsWith("droplist"))
			{
				StringTokenizer st = new StringTokenizer(_command, " ");
				st.nextToken();
				
				int npcId = Integer.parseInt(st.nextToken());
				int page = st.hasMoreTokens() ? Integer.parseInt(st.nextToken()) : 1;
				
				Npc.sendNpcDrop(activeChar, npcId, page);
			}
			else if (_command.startsWith("pvpzone"))
			{
				if (!activeChar.isGM())
					return;
				
				if (VoteZone.is_zone_1())
					activeChar.teleToLocation(Config.ZONE_1X + Rnd.get(-80, 80), Config.ZONE_1Y + Rnd.get(-80, 80), Config.ZONE_1Z, 0);
				else if (VoteZone.is_zone_2())
					activeChar.teleToLocation(Config.ZONE_2X + Rnd.get(-80, 80), Config.ZONE_2Y + Rnd.get(-80, 80), Config.ZONE_2Z, 0);
				else if (VoteZone.is_zone_3())
					activeChar.teleToLocation(Config.ZONE_3X + Rnd.get(-80, 80), Config.ZONE_3Y + Rnd.get(-80, 80), Config.ZONE_3Z, 0);
				else if (VoteZone.is_zone_4())
					activeChar.teleToLocation(Config.ZONE_4X + Rnd.get(-80, 80), Config.ZONE_4Y + Rnd.get(-80, 80), Config.ZONE_4Z, 0);
				else if (VoteZone.is_zone_5())
					activeChar.teleToLocation(Config.ZONE_5X + Rnd.get(-80, 80), Config.ZONE_5Y + Rnd.get(-80, 80), Config.ZONE_5Z, 0);
				else if (VoteZone.is_zone_6())
					activeChar.teleToLocation(Config.ZONE_6X + Rnd.get(-80, 80), Config.ZONE_6Y + Rnd.get(-80, 80), Config.ZONE_6Z, 0);
				else if (VoteZone.is_zone_7())
					activeChar.teleToLocation(Config.ZONE_7X + Rnd.get(-80, 80), Config.ZONE_7Y + Rnd.get(-80, 80), Config.ZONE_7Z, 0);
			}
			else if (_command.startsWith("tournament"))
			{
				final NpcHtmlMessage html = new NpcHtmlMessage(0);
				html.setFile("data/html/mods/tournament_zone.htm");
				html.replace("%time%", sdf.format(new Date(System.currentTimeMillis())));
				activeChar.sendPacket(html);
			}	
			else if (_command.startsWith("name_change"))
			{
				if (isBusyOrRestricted(activeChar) || activeChar.getNameChangeItemId() <= 0 || _command.length() <= 12)
					return;
				
				final String ip = extractClientIp(activeChar);
				
				try
				{
					String name = _command.substring(12).trim();
					
					if (name.length() > 16)
					{
						activeChar.sendMessage("The chosen name cannot exceed 16 characters in length.");
						return;
					}
					
					if (name.length() < 3)
					{
						activeChar.sendMessage("Your name can not be mention that 3 characters in length.");
						return;
					}
					
					if (!StringUtil.isValidPlayerName(name))
					{
						activeChar.sendMessage("The new name doesn't fit with the regex pattern.");
						return;
					}
					
					if (PlayerNameTable.getInstance().getPlayerObjectId(name) > 0)
					{
						activeChar.sendMessage("The chosen name already exists.");
						return;
					}
					
					if (activeChar.destroyItemByItemId("Name Change", activeChar.getNameChangeItemId(), 1, null, true))
					{
						activeChar.setNameChangeItemId(0);
						ChangeNameLog.auditGMAction(activeChar.getObjectId(), activeChar.getName(), name, ip);
						
						for (Player gm : World.getAllGMs())
							gm.sendPacket(new CreatureSay(0, Say2.SHOUT, "[Name]", activeChar.getName() + " mudou o nome para [" + name + "]"));
						
						activeChar.setName(name);
						PlayerNameTable.getInstance().updatePlayerData(activeChar, false);
						activeChar.sendPacket(new ExShowScreenMessage("Congratulations. Your name has been changed.", 6000, 0x02, true));
						activeChar.broadcastUserInfo();
						activeChar.store();
						activeChar.sendPacket(new PlaySound("ItemSound.quest_finish"));
					}
				}
				catch (Exception e)
				{
					activeChar.sendMessage("Fill out the field correctly.");
				}
			}
			else if (_command.startsWith("_clan_name_"))
			{
				if (isBusyOrRestricted(activeChar) || activeChar.getClanNameChangeItemId() <= 0 || _command.length() <= 12)
					return;
				
				final Clan clanold = activeChar.getClan();
				if (clanold == null || !activeChar.isClanLeader())
				{
					activeChar.sendPacket(SystemMessageId.YOU_ARE_NOT_AUTHORIZED_TO_DO_THAT);
					return;
				}
				
				final String ip = extractClientIp(activeChar);
				
				try
				{
					String name = _command.substring(12).trim();
					
					if (name.length() < 2 || name.length() > 16)
					{
						activeChar.sendPacket(SystemMessageId.CLAN_NAME_LENGTH_INCORRECT);
						return;
					}
					
					if (!StringUtil.isAlphaNumeric(name))
					{
						activeChar.sendPacket(SystemMessageId.CLAN_NAME_INVALID);
						return;
					}
					
					if (ClanTable.getInstance().getClanByName(name) != null)
					{
						// clan name is already taken
						activeChar.sendPacket(SystemMessage.getSystemMessage(SystemMessageId.S1_ALREADY_EXISTS).addString(name));
						return;
					}
					
					if (activeChar.destroyItemByItemId("Clan Name Change", activeChar.getClanNameChangeItemId(), 1, null, true))
					{
						activeChar.setClanNameChangeItemId(0);
						ChangeClanNameLog.auditGMAction(activeChar.getObjectId(), clanold.getName(), name, ip);
						
						for (Player gm : World.getAllGMs())
							gm.sendPacket(new CreatureSay(0, Say2.SHOUT, "[ClanName]", activeChar.getName() + " mudou o nome do clan para [" + name + "]"));
						
						clanold.setClanName(name);
						clanold.updateClanInDB();
						clanold.broadcastClanStatus();
						
						activeChar.broadcastUserInfo();
						activeChar.store();
						activeChar.sendPacket(new ExShowScreenMessage("Congratulations. Your Clan name has been changed.", 6000, 0x02, true));
						activeChar.sendPacket(new PlaySound("ItemSound.quest_finish"));
					}
				}
				catch (Exception e)
				{
					activeChar.sendMessage("Fill out the field correctly.");
				}
			}
			else if (_command.startsWith("_ally_name_"))
			{
				if (isBusyOrRestricted(activeChar) || activeChar.getAllyNameChangeItemId() <= 0 || _command.length() <= 12)
					return;
				
				final Clan clanold = activeChar.getClan();
				if (clanold == null || !activeChar.isClanLeader() || activeChar.getAllyId() == 0 || clanold.getClanId() != clanold.getAllyId())
				{
					activeChar.sendPacket(SystemMessageId.YOU_ARE_NOT_AUTHORIZED_TO_DO_THAT);
					return;
				}
				
				final String ip = extractClientIp(activeChar);
				
				try
				{
					String name = _command.substring(12).trim();
					
					if (!StringUtil.isAlphaNumeric(name))
					{
						activeChar.sendPacket(SystemMessageId.INCORRECT_ALLIANCE_NAME);
						return;
					}
					
					if (name.length() > 16 || name.length() < 2)
					{
						activeChar.sendPacket(SystemMessageId.INCORRECT_ALLIANCE_NAME_LENGTH);
						return;
					}
					
					if (ClanTable.getInstance().isAllyExists(name))
					{
						activeChar.sendPacket(SystemMessageId.ALLIANCE_ALREADY_EXISTS);
						return;
					}
					
					if (activeChar.destroyItemByItemId("Ally Name Change", activeChar.getAllyNameChangeItemId(), 1, null, true))
					{
						activeChar.setAllyNameChangeItemId(0);
						ChangeAllyNameLog.auditGMAction(activeChar.getObjectId(), clanold.getAllyName(), name, ip);
						
						for (Player gm : World.getAllGMs())
							gm.sendPacket(new CreatureSay(0, Say2.SHOUT, "[AllyName]", activeChar.getName() + " mudou o nome da Ally para [" + name + "]"));
						
						for (Clan clan : ClanTable.getInstance().getClanAllies(clanold.getAllyId()))
						{
							clan.setAllyName(name);
							clan.updateClanInDB();
						}
						activeChar.broadcastUserInfo();
						activeChar.store();
						activeChar.sendPacket(new ExShowScreenMessage("Congratulations. Your Ally name has been changed.", 6000, 0x02, true));
						activeChar.sendPacket(new PlaySound("ItemSound.quest_finish"));
					}
				}
				catch (Exception e)
				{
					activeChar.sendMessage("Fill out the field correctly.");
				}
			}
			else if (_command.startsWith("classe_change"))
			{
				if (!canUseServiceBypass(activeChar) || activeChar.getClassChangeItemId() <= 0)
					return;
				
				StringTokenizer st = new StringTokenizer(_command);
				st.nextToken();
				if (!st.hasMoreTokens())
					return;
				
				String type = st.nextToken();
				if (activeChar.getBaseClass() != activeChar.getClassId().getId())
				{
					activeChar.sendMessage("SYS: Voce precisa estar com sua Classe Base para usar este item.");
					activeChar.sendPacket(new ExShowScreenMessage("You is not with its base class.", 6000, 2, true));
					return;
				}
				if (activeChar.isOlympiadProtection())
				{
					activeChar.sendMessage("This Item Cannot Be Used On Olympiad Games.");
					return;
				}
				ClassChangeCoin(activeChar, type);
			}
			else if (_command.startsWith("classe_index"))
			{
				final NpcHtmlMessage html = new NpcHtmlMessage(0);
				html.setFile("data/html/mods/Coin Custom/classes.htm");
				activeChar.sendPacket(html);
				activeChar.sendPacket(ActionFailed.STATIC_PACKET);
			}
			else if (_command.startsWith("change_sex"))
			{
				if (isBusyOrRestricted(activeChar) || activeChar.getSexChangeItemId() <= 0)
					return;
				
				if (activeChar.destroyItemByItemId("Sex Change", activeChar.getSexChangeItemId(), 1, null, true))
				{
					activeChar.setSexChangeItemId(0);
					Sex male = Sex.MALE;
					Sex female = Sex.FEMALE;
					
					if (activeChar.getAppearance().getSex() == male)
					{
						activeChar.getAppearance().setSex(female);
						activeChar.sendPacket(new ExShowScreenMessage("Congratulations. Your Sex has been changed.", 6000, 0x02, true));
						activeChar.broadcastUserInfo();
						activeChar.decayMe();
						activeChar.spawnMe();
					}
					else if (activeChar.getAppearance().getSex() == female)
					{
						activeChar.getAppearance().setSex(male);
						activeChar.sendPacket(new ExShowScreenMessage("Congratulations. Your Sex has been changed.", 6000, 0x02, true));
						activeChar.broadcastUserInfo();
						activeChar.decayMe();
						activeChar.spawnMe();
					}
					
					for (Player gm : World.getAllGMs())
						gm.sendPacket(new CreatureSay(0, Say2.SHOUT, "SYS", activeChar.getName() + " acabou de trocar de Sexo."));
					
					ThreadPool.schedule(new Runnable()
					{
						@Override
						public void run()
						{
							activeChar.logout();
						}
					}, 2000);
				}
				
			}
			// Navigate throught Manor windows
			else if (_command.startsWith("manor_menu_select?"))
			{
				WorldObject object = activeChar.getTarget();
				if (object instanceof Npc && ((Npc) object).canInteract(activeChar))
					((Npc) object).onBypassFeedback(activeChar, _command);
			}
			else if (_command.startsWith("bbs_") || _command.startsWith("_bbs") || _command.startsWith("_friend") || _command.startsWith("_mail") || _command.startsWith("_block"))
			{
				CommunityBoard.getInstance().handleCommands(getClient(), _command);
			}
			else if (_command.startsWith("Quest "))
			{
				if (!activeChar.validateBypass(_command))
					return;
				
				String[] str = _command.substring(6).trim().split(" ", 2);
				if (str.length == 1)
					activeChar.processQuestEvent(str[0], "");
				else
					activeChar.processQuestEvent(str[0], str[1]);
			}
			else if (_command.startsWith("bp_balance"))
			{
				if (!activeChar.isGM())
				{
					_log.warning(activeChar.getName() + " tried to use bp_balance without GM access.");
					return;
				}
				
				if (_command.length() <= 11)
					return;
				
				String bp = _command.substring(11);
				StringTokenizer st = new StringTokenizer(bp);
				
				if (st.countTokens() != 1)
					return;
				
				int classId = Integer.parseInt(st.nextToken());
				if (classId < 88 || classId > 118)
					return;
				
				AdminBalancer.sendBalanceWindow(classId, activeChar);
			}
			else if (_command.startsWith("bp_add"))
			{
				if (!activeChar.isGM())
				{
					_log.warning(activeChar.getName() + " tried to use bp_add without GM access.");
					return;
				}
				
				if (_command.length() <= 7)
					return;
				
				String bp = _command.substring(7);
				StringTokenizer st = new StringTokenizer(bp);
				
				if (st.countTokens() != 3)
					return;
				
				String stat = st.nextToken();
				int classId = Integer.parseInt(st.nextToken()),
					value = Integer.parseInt(st.nextToken());
				
				if (!VALID_BALANCE_STATS.contains(stat) || classId < 88 || classId > 118 || value < 0 || value > 10000)
					return;
				
				if (Config.GMAUDIT)
					GMAUDIT_LOG.info(activeChar.getName() + " [" + activeChar.getObjectId() + "] used '" + _command + "'");
				
				BalancerEdit.editStat(stat, classId, value, true);
				AdminBalancer.sendBalanceWindow(classId, activeChar);
			}
			else if (_command.startsWith("bp_rem"))
			{
				if (!activeChar.isGM())
				{
					_log.warning(activeChar.getName() + " tried to use bp_rem without GM access.");
					return;
				}
				
				if (_command.length() <= 7)
					return;
				
				String bp = _command.substring(7);
				StringTokenizer st = new StringTokenizer(bp);
				
				if (st.countTokens() != 3)
					return;
				
				String stat = st.nextToken();
				int classId = Integer.parseInt(st.nextToken()),
					value = Integer.parseInt(st.nextToken());
				
				if (!VALID_BALANCE_STATS.contains(stat) || classId < 88 || classId > 118 || value < 0 || value > 10000)
					return;
				
				if (Config.GMAUDIT)
					GMAUDIT_LOG.info(activeChar.getName() + " [" + activeChar.getObjectId() + "] used '" + _command + "'");
				
				BalancerEdit.editStat(stat, classId, value, false);
				AdminBalancer.sendBalanceWindow(classId, activeChar);
			}
			else if (_command.startsWith("_match"))
			{
				String params = _command.substring(_command.indexOf("?") + 1);
				StringTokenizer st = new StringTokenizer(params, "&");
				int heroclass = Integer.parseInt(st.nextToken().split("=")[1]);
				int heropage = Integer.parseInt(st.nextToken().split("=")[1]);
				int heroid = Hero.getInstance().getHeroByClass(heroclass);
				if (heroid > 0)
					Hero.getInstance().showHeroFights(activeChar, heroclass, heroid, heropage);
			}
			else if (_command.startsWith("_diary"))
			{
				String params = _command.substring(_command.indexOf("?") + 1);
				StringTokenizer st = new StringTokenizer(params, "&");
				int heroclass = Integer.parseInt(st.nextToken().split("=")[1]);
				int heropage = Integer.parseInt(st.nextToken().split("=")[1]);
				int heroid = Hero.getInstance().getHeroByClass(heroclass);
				if (heroid > 0)
					Hero.getInstance().showHeroDiary(activeChar, heroclass, heroid, heropage);
			}
			else if (_command.startsWith("arenachange")) // change
			{
				final boolean isManager = activeChar.getCurrentFolkNPC() instanceof OlympiadManagerNpc;
				if (!isManager)
				{
					// Without npc, command can be used only in observer mode on arena
					if (!activeChar.isInObserverMode() || activeChar.isInOlympiadMode() || activeChar.getOlympiadGameId() < 0)
						return;
				}
				
				if (OlympiadManager.getInstance().isRegisteredInComp(activeChar))
				{
					activeChar.sendPacket(SystemMessageId.WHILE_YOU_ARE_ON_THE_WAITING_LIST_YOU_ARE_NOT_ALLOWED_TO_WATCH_THE_GAME);
					return;
				}
				
				final int arenaId = Integer.parseInt(_command.substring(12).trim());
				activeChar.enterOlympiadObserverMode(arenaId);
			}
			else if (_command.startsWith("tournament_observe"))
			{
				if (activeChar._inEventTvT || activeChar._inEventCTF)
				{
					activeChar.sendMessage("You already participated in the event tvt/ctf/pvp event!");
					return;
				}
				
				if (!canUseServiceBypass(activeChar))
					return;
				
				StringTokenizer st = new StringTokenizer(_command);
				st.nextToken();
				if (st.countTokens() < 3)
					return;
				
				final int x = Integer.parseInt(st.nextToken());
				final int y = Integer.parseInt(st.nextToken());
				final int z = Integer.parseInt(st.nextToken());
				
				if (!isValidTournamentObserverLoc(x, y, z))
				{
					_log.warning(activeChar.getName() + " sent invalid tournament_observe coords: " + x + ", " + y + ", " + z);
					return;
				}
				
				activeChar.setArenaObserv(true);
				activeChar.enterTvTObserverMode(x, y, z);
			}
			else if (_command.startsWith("donation"))
				DonationManager.getInstance().handleBypass(activeChar, _command.substring(9));
		}
		catch (Exception e)
		{
			_log.log(Level.WARNING, "Bad RequestBypassToServer: " + e, e);
		}
	}
	
	public static void Incorrect_item(Player activeChar)
	{
		activeChar.sendPacket(ActionFailed.STATIC_PACKET);
		String filename = "data/html/mods/Coin Custom/NoItem.htm";
		NpcHtmlMessage html = new NpcHtmlMessage(0);
		html.setFile(filename);
		activeChar.sendPacket(html);
	}
	
	
	private static void playerHelp(Player activeChar, String path)
	{
		if (path.indexOf("..") != -1)
			return;
		
		final StringTokenizer st = new StringTokenizer(path);
		final String[] cmd = st.nextToken().split("#");
		
		final NpcHtmlMessage html = new NpcHtmlMessage(0);
		html.setFile("data/html/help/" + cmd[0]);
		if (cmd.length > 1)
			html.setItemId(Integer.parseInt(cmd[1]));
		html.disableValidation();
		activeChar.sendPacket(html);
	}
	
	private static boolean isBusyOrRestricted(Player activeChar)
	{
		return activeChar.isDead()
			|| activeChar.isAlikeDead()
			|| activeChar.isInStoreMode()
			|| activeChar.isProcessingTransaction()
			|| activeChar.getActiveTradeList() != null
			|| activeChar.getActiveWarehouse() != null
			|| activeChar.isInOlympiadMode()
			|| OlympiadManager.getInstance().isRegistered(activeChar)
			|| activeChar.isInJail();
	}
	
	private static boolean canUseServiceBypass(Player activeChar)
	{
		return !isBusyOrRestricted(activeChar) && !activeChar.isInCombat() && !activeChar.isCursedWeaponEquipped();
	}
	
	private static String extractClientIp(Player activeChar)
	{
		if (activeChar.getClient() == null)
			return "unknown";
		
		final String clientInfo = activeChar.getClient().toString();
		final int ipIdx = clientInfo.indexOf(" - IP: ");
		final int endIdx = clientInfo.lastIndexOf("]");
		if (ipIdx >= 0 && endIdx > ipIdx + 7)
			return clientInfo.substring(ipIdx + 7, endIdx);
		
		return "unknown";
	}
	
	private static boolean isValidTournamentObserverLoc(int x, int y, int z)
	{
		final int[][][] arenaSets =
		{
			Config.ARENA_EVENT_LOCS_1X1,
			Config.ARENA_EVENT_LOCS,
			Config.ARENA_EVENT_LOCS_5X5,
			Config.ARENA_EVENT_LOCS_9X9
		};
		
		for (int[][] arenaSet : arenaSets)
		{
			if (arenaSet == null)
				continue;
			
			for (int[] loc : arenaSet)
			{
				if (loc != null && loc.length >= 3 && loc[0] == x && loc[1] == y && loc[2] == z)
					return true;
			}
		}
		return false;
	}
	
	private static void ClassChangeCoin(Player player, String type)
	{
		if ("---SELECIONE---".equals(type))
		{
			NpcHtmlMessage html = new NpcHtmlMessage(0);
			html.setFile("data/html/mods/Coin Custom/classes.htm");
			player.sendPacket(html);
			player.sendPacket(ActionFailed.STATIC_PACKET);
			player.sendMessage("Por favor, Selecione a Classe desejada para continuar.");
			return;
		}
		
		final Integer targetClassId = CLASS_CHANGE_TARGETS.get(type);
		if (targetClassId == null)
			return;
		
		if (player.getClassId().getId() == targetClassId)
		{
			player.sendMessage("Desculpe, voce ja esta com a Classe " + player.getTemplate().getClassName() + ".");
			return;
		}
		
		if (player.getClassChangeItemId() <= 0 || !player.destroyItemByItemId("Classe Change", player.getClassChangeItemId(), 1, null, true))
			return;
		
		player.setClassChangeItemId(0);
		RemoverSkills(player);
		player.setClassId(targetClassId);
		if (!player.isSubClassActive())
			player.setBaseClass(targetClassId);
		Finish(player);
	}
	
	private static void RemoverSkills(Player activeChar)
	{
		for (L2Skill s : activeChar.getSkills().values())
			activeChar.removeSkill(s);
	}
	
	public static void Finish(Player activeChar)
	{
		String newclass = activeChar.getTemplate().getClassName();
		
		activeChar.sendMessage(activeChar.getName() + " is now a " + newclass + ".");
		activeChar.sendPacket(new ExShowScreenMessage("Congratulations. You is now a " + newclass + ".", 6000, 0x02, true));
		
		activeChar.refreshOverloaded();
		activeChar.store();
		activeChar.sendPacket(new HennaInfo(activeChar));
		activeChar.sendSkillList();
		activeChar.broadcastUserInfo();
		
		activeChar.sendPacket(new PlaySound("ItemSound.quest_finish"));
		
		for (Player gm : World.getAllGMs())
			gm.sendPacket(new CreatureSay(0, Say2.SHOUT, "Chat Manager", activeChar.getName() + " acabou de trocar sua Classe Base."));
		
		if (activeChar.isNoble())
		{
			StatsSet playerStat = Olympiad.getNobleStats(activeChar.getObjectId());
			if (!(playerStat == null))
			{
				AdminEditChar.updateClasse(activeChar);
				AdminEditChar.DeleteHero(activeChar);
				activeChar.sendMessage("You now has " + Olympiad.getInstance().getNoblePoints(activeChar.getObjectId()) + " Olympiad points.");
			}
		}
		
		try (Connection con = L2DatabaseFactory.getInstance().getConnection();
			PreparedStatement statement = con.prepareStatement("DELETE FROM character_hennas WHERE char_obj_id=? AND class_index=?"))
		{
			// Remove all henna info stored for this sub-class.
			statement.setInt(1, activeChar.getObjectId());
			statement.setInt(2, 0);
			statement.execute();
		}
		catch (Exception e)
		{
			_log.warning("Class Item: " + e);
		}
		
		activeChar.logout(true);
		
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
}