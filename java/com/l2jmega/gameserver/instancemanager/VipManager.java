package com.l2jmega.gameserver.instancemanager;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.Calendar;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledFuture;
import java.util.logging.Logger;

import com.l2jmega.commons.concurrent.ThreadPool;
import com.l2jmega.L2DatabaseFactory;
import com.l2jmega.gameserver.model.World;
import com.l2jmega.gameserver.model.actor.instance.Player;
import com.l2jmega.gameserver.network.serverpackets.ExShowScreenMessage;
import hwid.HwidConfig;

/**
 * @author rapfersan92
 */
public class VipManager
{
    private static final Logger _log = Logger.getLogger(VipManager.class.getName());

    private final Map<Integer, Long> _vips;
    protected final Map<Integer, Long> _vipsTask;
    private final Set<Integer> _eternalVips;
    private ScheduledFuture<?> _scheduler;

    public static VipManager getInstance()
    {
        return SingletonHolder._instance;
    }

    protected VipManager()
    {
        _vips = new ConcurrentHashMap<>();
        _vipsTask = new ConcurrentHashMap<>();
        _eternalVips = ConcurrentHashMap.newKeySet();
        _scheduler = ThreadPool.scheduleAtFixedRate(new VipTask(), 1000, 1000);
        load();
    }

    public void reload()
    {
        _vips.clear();
        _vipsTask.clear();
        _eternalVips.clear();
        if (_scheduler != null)
            _scheduler.cancel(true);
        _scheduler = ThreadPool.scheduleAtFixedRate(new VipTask(), 1000, 1000);
        load();
    }

    public void load()
    {
        try (Connection con = L2DatabaseFactory.getInstance().getConnection())
        {
            try (PreparedStatement createStmt = con.prepareStatement(
                "CREATE TABLE IF NOT EXISTS free_vip_claimed ("
                + "id INT AUTO_INCREMENT PRIMARY KEY, "
                + "account_name VARCHAR(45) NOT NULL DEFAULT '', "
                + "ip VARCHAR(45) NOT NULL DEFAULT '', "
                + "hwid VARCHAR(64) NOT NULL DEFAULT '', "
                + "claimed_at BIGINT NOT NULL DEFAULT 0, "
                + "INDEX idx_free_vip_acc (account_name), "
                + "INDEX idx_free_vip_ip (ip), "
                + "INDEX idx_free_vip_hwid (hwid)"
                + ") ENGINE=InnoDB DEFAULT CHARSET=utf8"))
            {
                createStmt.execute();
            }

            try (PreparedStatement statement = con.prepareStatement("SELECT objectId, duration, is_free_vip_used FROM character_vip ORDER BY objectId");
                 ResultSet rs = statement.executeQuery())
            {
                while (rs.next())
                    _vips.put(rs.getInt("objectId"), rs.getLong("duration"));
            }

            try (PreparedStatement statement = con.prepareStatement("SELECT obj_Id FROM characters_vip_eterno WHERE vip = 1");
                 ResultSet rs = statement.executeQuery())
            {
                while (rs.next())
                    _eternalVips.add(rs.getInt("obj_Id"));
            }
        }
        catch (Exception e)
        {
            _log.warning("Exception: VipManager load: " + e.getMessage());
        }

        _log.info("VipManager: Loaded " + _vips.size() + " temporary VIPs and " + _eternalVips.size() + " eternal VIPs.");
    }

    public boolean hasUsedFreeVip(int objectId)
    {
        try (Connection con = L2DatabaseFactory.getInstance().getConnection())
        {
            PreparedStatement statement = con.prepareStatement("SELECT is_free_vip_used FROM character_vip WHERE objectId = ?");
            statement.setInt(1, objectId);
            ResultSet rs = statement.executeQuery();
            if (rs.next())
            {
                boolean used = rs.getBoolean("is_free_vip_used");
                rs.close();
                statement.close();
                return used;
            }
            rs.close();
            statement.close();
        }
        catch (Exception e)
        {
            _log.warning("Exception: VipManager hasUsedFreeVip: " + e.getMessage());
        }
        return false;
    }

    public void addVip(int objectId, long duration)
    {
        addVip(objectId, duration, false); // Compatibilidade com outros VIPs
    }

    public static String getPlayerIp(Player player)
    {
        if (player == null || player.getClient() == null || player.getClient().getConnection() == null || player.getClient().getConnection().getInetAddress() == null)
            return "";
        final String ip = player.getClient().getConnection().getInetAddress().getHostAddress();
        return ip == null ? "" : ip.trim();
    }

    public static String getPlayerHwid(Player player)
    {
        if (!HwidConfig.ALLOW_GUARD_SYSTEM || player == null || player.getClient() == null)
            return "";
        final String hwid = player.getClient().getHWID();
        return hwid == null ? "" : hwid.trim();
    }

    public boolean hasUsedFreeVip(Player player)
    {
        if (player == null)
            return false;

        if (hasUsedFreeVip(player.getObjectId()))
            return true;

        final String accountName = player.getAccountName() == null ? "" : player.getAccountName().trim();
        final String ip = getPlayerIp(player);
        final String hwid = getPlayerHwid(player);

        final StringBuilder sql = new StringBuilder("SELECT id FROM free_vip_claimed WHERE ");
        final java.util.List<String> conditions = new java.util.ArrayList<>(3);
        final java.util.List<String> params = new java.util.ArrayList<>(3);

        if (!accountName.isEmpty())
        {
            conditions.add("account_name = ?");
            params.add(accountName);
        }
        if (!ip.isEmpty())
        {
            conditions.add("ip = ?");
            params.add(ip);
        }
        if (!hwid.isEmpty())
        {
            conditions.add("hwid = ?");
            params.add(hwid);
        }

        if (conditions.isEmpty())
            return false;

        sql.append(String.join(" OR ", conditions)).append(" LIMIT 1");

        try (Connection con = L2DatabaseFactory.getInstance().getConnection();
             PreparedStatement statement = con.prepareStatement(sql.toString()))
        {
            for (int i = 0; i < params.size(); i++)
                statement.setString(i + 1, params.get(i));

            try (ResultSet rs = statement.executeQuery())
            {
                return rs.next();
            }
        }
        catch (Exception e)
        {
            _log.warning("Exception: VipManager hasUsedFreeVip(Player): " + e.getMessage());
        }
        return false;
    }

    public void recordFreeVipClaim(Player player)
    {
        if (player == null)
            return;

        final String accountName = player.getAccountName() == null ? "" : player.getAccountName().trim();
        final String ip = getPlayerIp(player);
        final String hwid = getPlayerHwid(player);

        if (accountName.isEmpty() && ip.isEmpty() && hwid.isEmpty())
            return;

        try (Connection con = L2DatabaseFactory.getInstance().getConnection();
             PreparedStatement statement = con.prepareStatement("INSERT INTO free_vip_claimed (account_name, ip, hwid, claimed_at) VALUES (?, ?, ?, ?)"))
        {
            statement.setString(1, accountName);
            statement.setString(2, ip);
            statement.setString(3, hwid);
            statement.setLong(4, System.currentTimeMillis());
            statement.execute();
        }
        catch (Exception e)
        {
            _log.warning("Exception: VipManager recordFreeVipClaim: " + e.getMessage());
        }
    }

    public void addVip(int objectId, long duration, boolean isFreeVip)
    {
        final Player player = World.getInstance().getPlayer(objectId);
        if (isFreeVip && (player != null ? hasUsedFreeVip(player) : hasUsedFreeVip(objectId)))
        {
            if (player != null)
                player.sendMessage("Você já usou seu VIP Free e não pode obtê-lo novamente.");
            return;
        }

        if (_vips.containsKey(objectId))
        {
            updateVip(objectId, duration);
            if (isFreeVip)
            {
                try (Connection con = L2DatabaseFactory.getInstance().getConnection();
                     PreparedStatement stmt = con.prepareStatement("UPDATE character_vip SET is_free_vip_used = ? WHERE objectId = ?"))
                {
                    stmt.setBoolean(1, true);
                    stmt.setInt(2, objectId);
                    stmt.execute();
                }
                catch (Exception e)
                {
                    _log.warning("Exception: VipManager mark free vip used: " + e.getMessage());
                }
                recordFreeVipClaim(player);
            }
            return;
        }

        _vips.put(objectId, duration);
        _vipsTask.put(objectId, duration);
        addVipPrivileges(objectId, true);

        if (isFreeVip)
            recordFreeVipClaim(player);

        try (Connection con = L2DatabaseFactory.getInstance().getConnection())
        {
            try (PreparedStatement checkStmt = con.prepareStatement("SELECT objectId FROM character_vip WHERE objectId = ?"))
            {
                checkStmt.setInt(1, objectId);
                try (ResultSet rs = checkStmt.executeQuery())
                {
                    if (rs.next())
                    {
                        try (PreparedStatement updateStmt = con.prepareStatement("UPDATE character_vip SET duration = ?, is_free_vip_used = ? WHERE objectId = ?"))
                        {
                            updateStmt.setLong(1, duration);
                            updateStmt.setBoolean(2, isFreeVip);
                            updateStmt.setInt(3, objectId);
                            updateStmt.execute();
                        }
                    }
                    else
                    {
                        try (PreparedStatement insertStmt = con.prepareStatement("INSERT INTO character_vip (objectId, duration, is_free_vip_used) VALUES (?, ?, ?)"))
                        {
                            insertStmt.setInt(1, objectId);
                            insertStmt.setLong(2, duration);
                            insertStmt.setBoolean(3, isFreeVip);
                            insertStmt.execute();
                        }
                    }
                }
            }
        }
        catch (Exception e)
        {
            _log.warning("Exception: VipManager addVip: " + e.getMessage());
        }
    }

    public void updateVip(int objectId, long duration)
    {
        _vips.put(objectId, duration);
        _vipsTask.put(objectId, duration);

        final Player player = World.getInstance().getPlayer(objectId);
        if (player != null)
        {
            player.sendMessage("Seus privilégios VIP foram atualizados. Você tem " + (duration - System.currentTimeMillis()) / 86400000 + " dias restantes.");
            player.broadcastUserInfo();
        }

        try (Connection con = L2DatabaseFactory.getInstance().getConnection())
        {
            PreparedStatement statement = con.prepareStatement("UPDATE character_vip SET duration = ? WHERE objectId = ?");
            statement.setLong(1, duration);
            statement.setInt(2, objectId);
            statement.execute();
            statement.close();
        }
        catch (Exception e)
        {
            _log.warning("Exception: VipManager updateVip: " + e.getMessage());
        }
    }

    public void removeVip(final int objectId)
    {
        _vips.remove(objectId);
        _vipsTask.remove(objectId);
        removeVipPrivileges(objectId, false);

        // Não deletar a entrada do banco para manter is_free_vip_used
        ThreadPool.execute(() ->
        {
            try (Connection con = L2DatabaseFactory.getInstance().getConnection())
            {
                PreparedStatement statement = con.prepareStatement("UPDATE character_vip SET duration = 0 WHERE objectId = ?");
                statement.setInt(1, objectId);
                statement.execute();
                statement.close();
            }
            catch (Exception e)
            {
                _log.log(java.util.logging.Level.SEVERE, "Exception: VipManager removeVip: " + e.getMessage(), e);
            }
        });
    }

    public void setEternalVip(int objectId, boolean enabled)
    {
        if (enabled)
            _eternalVips.add(objectId);
        else
            _eternalVips.remove(objectId);
    }

    public boolean hasEternalVip(int objectId)
    {
        return _eternalVips.contains(objectId);
    }

    public boolean hasVipPrivileges(int objectId)
    {
        // 1. VIP temporário (tabela character_vip)
        if (_vips.containsKey(objectId))
        {
            long vipEndTime = _vips.get(objectId);
            if (System.currentTimeMillis() < vipEndTime)
                return true;
        }

        // 2. VIP eterno (tabela characters_vip_eterno)
        return hasEternalVip(objectId);
    }

    /**
     * Calcula a nova data de expiração somando dias exatos via Calendar.add,
     * preservando o tempo restante caso o jogador já possua VIP temporário ativo.
     * @param objectId ID do personagem
     * @param days quantidade de dias a adicionar
     * @return timestamp (ms) da nova expiração
     */
    public long extendVipDays(int objectId, int days)
    {
        long now = System.currentTimeMillis();
        long baseTime = Math.max(now, getVipDuration(objectId));

        Calendar calendar = Calendar.getInstance();
        calendar.setTimeInMillis(baseTime);
        calendar.add(Calendar.DAY_OF_MONTH, days);
        long endTime = calendar.getTimeInMillis();

        if (hasVipPrivileges(objectId))
            updateVip(objectId, endTime);
        else
            addVip(objectId, endTime);

        return endTime;
    }

    public long getVipDuration(int objectId)
    {
        return _vips.getOrDefault(objectId, 0L);
    }

    public void addVipTask(int objectId, long duration)
    {
        if (duration <= 0L)
            return;
        _vipsTask.put(objectId, duration);
    }

    public void removeVipTask(int objectId)
    {
        _vipsTask.remove(objectId);
    }

    public void addVipPrivileges(int objectId, boolean apply)
    {
        final Player player = World.getInstance().getPlayer(objectId);
        if (player != null)
        {
            player.setVip(true);
            player.sendMessage("Você agora é um membro VIP! Aproveite seus privilégios.");
            player.broadcastUserInfo();
        }
    }

    public void removeVipPrivileges(int objectId, boolean apply)
    {
        final Player player = World.getInstance().getPlayer(objectId);
        if (player != null)
        {
            player.setVip(false);
            player.sendMessage("Seus privilégios VIP foram removidos.");
            player.broadcastUserInfo();
        }
    }

    public class VipTask implements Runnable
    {
        @Override
        public final void run()
        {
            if (_vipsTask.isEmpty())
                return;

            for (Map.Entry<Integer, Long> entry : _vipsTask.entrySet())
            {
                final long duration = entry.getValue();
                if (System.currentTimeMillis() > duration)
                {
                    final int objectId = entry.getKey();
                    removeVip(objectId);

                    final Player player = World.getInstance().getPlayer(objectId);
                    if (player != null)
                    {
                        player.sendPacket(new ExShowScreenMessage("Seus privilégios VIP foram removidos.", 10000));
                        player.sendMessage("Seus privilégios VIP expiraram.");
                    }
                }
            }
        }
    }

    private static class SingletonHolder
    {
        protected static final VipManager _instance = new VipManager();
    }
}