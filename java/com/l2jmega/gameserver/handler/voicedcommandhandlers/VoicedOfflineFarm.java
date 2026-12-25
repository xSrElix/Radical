package com.l2jmega.gameserver.handler.voicedcommandhandlers;

import java.sql.Connection;
import java.sql.PreparedStatement;

import com.l2jmega.Config;
import com.l2jmega.L2DatabaseFactory;
import com.l2jmega.gameserver.instancemanager.VipManager;
import com.l2jmega.gameserver.instancemanager.bossInstancedEvent.BossEvent;
import com.l2jmega.gameserver.handler.IVoicedCommandHandler;
import com.l2jmega.gameserver.model.World;
import com.l2jmega.gameserver.model.actor.Playable;
import com.l2jmega.gameserver.model.actor.instance.Player;
import com.l2jmega.gameserver.model.olympiad.OlympiadManager;
import com.l2jmega.gameserver.model.zone.ZoneId;
import com.l2jmega.gameserver.network.L2GameClient;
import com.l2jmega.gameserver.network.serverpackets.ExShowScreenMessage;
import com.l2jmega.gameserver.network.serverpackets.ExShowScreenMessage.SMPOS;
import com.l2jmega.commons.concurrent.ThreadPool;

public class VoicedOfflineFarm implements IVoicedCommandHandler
{
    private static final String[] COMMANDS = { "offline", "offlinefarm", "offlinestop" };

    @Override
    public boolean useVoicedCommand(String command, Player activeChar, String params)
    {
        final L2GameClient client = activeChar.getClient();
        if (client == null)
            return true;

        // ==================== OFFLINE STOP ====================
        if (command.equalsIgnoreCase("offlinestop"))
        {
            if (activeChar.isOfflineFarmPending())
            {
                activeChar.setOfflineFarmPending(false);
                activeChar.setIsInvul(false);
                activeChar.restoreOriginalAppearance();
                activeChar.sendMessage("Ativação do Offline Farm cancelada.");
                return true;
            }

            if (!client.isAccountInOfflineMode())
            {
                activeChar.sendMessage("Você não está em Offline Farm.");
                return true;
            }

            client.setAccountInOfflineMode(false, null);
            activeChar.sendMessage("Offline Farm desativado com sucesso!");
            activeChar.sendPacket(new ExShowScreenMessage("Offline Farm desativado!", 8000, SMPOS.TOP_CENTER, true));
            return true;
        }

        if (!Config.OFFLINE_FARM_ENABLED)
        {
            activeChar.sendMessage("Offline Farm está desativado no servidor.");
            return true;
        }

        if (activeChar.isOfflineFarmPending() || activeChar.isInOfflineMode())
        {
            activeChar.sendMessage("Offline Farm já está em ativação.");
            return true;
        }

        if (client.isAccountInOfflineMode())
        {
            activeChar.sendMessage("Sua conta já está em Offline Farm com o personagem: " + client.getOfflineCharName());
            return true;
        }

        if (Config.OFFLINE_FARM_REQUIRE_AUTOFARM && !activeChar.isAutoFarm())
        {
            activeChar.sendMessage("Você precisa ativar o AutoFarm primeiro com .autofarm");
            return true;
        }

        if (!canEnterOfflineFarm(activeChar))
        {
            activeChar.sendMessage("Você não pode ativar o Offline Farm neste estado ou local (PvP Flag, ataque de/contra jogador, Zona de Paz/Siege/Evento/Olimpíada).");
            return true;
        }

        if (client.getConnection() == null || client.getConnection().getInetAddress() == null)
            return true;

        // ==================== VERIFICA LIMITE POR IP CORRETAMENTE ====================
        boolean isVip = VipManager.getInstance().hasVipPrivileges(activeChar.getObjectId());
        if (Config.OFFLINE_FARM_ONLY_VIP && !isVip)
        {
            activeChar.sendMessage("O Offline Farm está disponível apenas para jogadores VIP.");
            return true;
        }
        int maxOfflineAllowed = isVip ? Config.OFFLINE_FARM_VIP_MAX_ACCOUNTS_PER_IP : Config.OFFLINE_FARM_FREE_MAX_ACCOUNTS_PER_IP;
        String myIp = client.getConnection().getInetAddress().getHostAddress();

        int offlineCount = 0;
        for (Player player : World.getInstance().getPlayers())
        {
            if (player.isInOfflineMode() || player.isOfflineFarmPending())
            {
                String playerIp = player.getOfflineIp();
                if (playerIp == null || playerIp.equals("0.0.0.0") || playerIp.isEmpty())
                    continue;

                if (playerIp.equals(myIp))
                    offlineCount++;
            }
        }

        if (offlineCount >= maxOfflineAllowed)
        {
            String tipo = isVip ? "VIP" : "FREE";
            activeChar.sendMessage("Limite de " + maxOfflineAllowed + " Offline Farm por IP atingido (" + tipo + ")!");
            activeChar.sendPacket(new ExShowScreenMessage("Limite atingido: " + maxOfflineAllowed + " por IP (" + tipo + ")", 8000, SMPOS.TOP_CENTER, true));
            return true;
        }

        // ==================== PRÉ-VALIDAÇÃO DO ITEM (FREE) SEM CONSUMIR ANTES DOS 5s ====================
        if (!isVip)
        {
            if (activeChar.getInventory().getInventoryItemCount(Config.OFFLINE_FARM_ITEM_ID, -1) < Config.OFFLINE_FARM_ITEM_COUNT)
            {
                activeChar.sendMessage("Você precisa de " + Config.OFFLINE_FARM_ITEM_COUNT + "x Offline Farm Coin (ID: " + Config.OFFLINE_FARM_ITEM_ID + ")");
                return true;
            }
        }
        else
        {
            activeChar.sendMessage("[VIP] Offline Farm ativado gratuitamente!");
        }

        // ==================== SALVA O IP, APARÊNCIA E ATIVA INVUL PÓS-VALIDAÇÃO ====================
        activeChar.setOfflineFarmPending(true);
        activeChar.clearOfflineIp();
        activeChar.setOfflineIp(myIp);
        activeChar.setOfflineFarmAppearance();
        activeChar.setIsInvul(true);
        activeChar.sendPacket(new ExShowScreenMessage("Offline Farm ativado! Desconectando em 5 segundos...", 8000, SMPOS.TOP_CENTER, true));

        ThreadPool.schedule(() -> {
            try
            {
                if (!activeChar.isOnline() || !activeChar.isOfflineFarmPending() || !canEnterOfflineFarm(activeChar))
                {
                    activeChar.setIsInvul(false);
                    activeChar.restoreOriginalAppearance();
                    return;
                }

                if (!isVip && !activeChar.destroyItemByItemId("OfflineFarm", Config.OFFLINE_FARM_ITEM_ID, Config.OFFLINE_FARM_ITEM_COUNT, activeChar, true))
                {
                    activeChar.setIsInvul(false);
                    activeChar.restoreOriginalAppearance();
                    activeChar.sendMessage("Você precisa de " + Config.OFFLINE_FARM_ITEM_COUNT + "x Offline Farm Coin (ID: " + Config.OFFLINE_FARM_ITEM_ID + ")");
                    return;
                }

                try (Connection con = L2DatabaseFactory.getInstance().getConnection())
                {
                    activeChar.storeAutoSoulShots();
                    activeChar.store();
                    activeChar.storeEffect(true);

                    try (PreparedStatement ps = con.prepareStatement("UPDATE accounts SET lastIP = ? WHERE login = ?"))
                    {
                        ps.setString(1, myIp);
                        ps.setString(2, activeChar.getAccountName());
                        ps.executeUpdate();
                    }

                    final L2GameClient activeClient = activeChar.getClient();
                    if (activeClient == null)
                    {
                        activeChar.setIsInvul(false);
                        activeChar.restoreOriginalAppearance();
                        return;
                    }

                    activeClient.setAccountInOfflineMode(true, activeChar.getName());
                    activeChar.sendPacket(new ExShowScreenMessage("Offline Farm ativado com sucesso!", 5000, SMPOS.TOP_CENTER, true));
                    activeClient.closeOffline();
                }
            }
            catch (Exception e)
            {
                activeChar.setIsInvul(false);
                activeChar.restoreOriginalAppearance();
                e.printStackTrace();
            }
            finally
            {
                activeChar.setOfflineFarmPending(false);
            }
        }, 5000);

        return true;
    }

    private static boolean canEnterOfflineFarm(Player activeChar)
    {
        if (activeChar.isDead()
            || activeChar.isAlikeDead()
            || activeChar.getPvpFlag() > 0
            || activeChar.isInStoreMode()
            || activeChar.isCrafting()
            || activeChar.isProcessingTransaction()
            || activeChar.getActiveTradeList() != null
            || activeChar.getActiveWarehouse() != null
            || activeChar.isInJail()
            || activeChar.isCursedWeaponEquipped()
            || activeChar.isInOlympiadMode()
            || activeChar.isAio()
            || activeChar.isAioEterno()
            || OlympiadManager.getInstance().isRegistered(activeChar)
            || activeChar.isOlympiadProtection()
            || activeChar._inEventTvT
            || activeChar._inEventCTF
            || activeChar.isInLastHero()
            || activeChar.isArenaProtection()
            || activeChar.isInArenaEvent()
            || BossEvent.getInstance().eventPlayers.contains(activeChar)
            || activeChar.isInsideZone(ZoneId.PEACE)
            || activeChar.isInsideZone(ZoneId.SIEGE)
            || activeChar.isInsideZone(ZoneId.OLYMPIAD))
            return false;

        if (activeChar.getTarget() instanceof Playable
            && activeChar.getTarget() != activeChar
            && activeChar.getTarget() != activeChar.getPet()
            && (activeChar.isAttackingNow() || activeChar.isCastingNow() || activeChar.isCastingSimultaneouslyNow()))
            return false;

        if (activeChar.getAI().getTarget() instanceof Playable
            && activeChar.getAI().getTarget() != activeChar
            && activeChar.getAI().getTarget() != activeChar.getPet())
            return false;

        for (Player other : activeChar.getKnownTypeInRadius(Player.class, 2000))
        {
            if (other == null || other == activeChar || other.isDead())
                continue;

            if ((other.getTarget() == activeChar || other.getAI().getTarget() == activeChar)
                && (other.isAttackingNow() || other.isCastingNow() || other.isCastingSimultaneouslyNow()))
                return false;
        }

        return true;
    }

    @Override
    public String[] getVoicedCommandList()
    {
        return COMMANDS;
    }
}