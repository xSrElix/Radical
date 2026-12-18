package com.l2jmega.gameserver.network;

import hwid.Hwid;

import java.net.InetAddress;
import java.nio.ByteBuffer;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.Future;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.locks.ReentrantLock;
import java.util.logging.Level;
import java.util.logging.Logger;

import com.l2jmega.commons.concurrent.ThreadPool;
import com.l2jmega.commons.mmocore.MMOClient;
import com.l2jmega.commons.mmocore.MMOConnection;
import com.l2jmega.commons.mmocore.ReceivablePacket;

import Base.AutoFarm.AutofarmPlayerRoutine;

import com.l2jmega.Config;
import com.l2jmega.L2DatabaseFactory;
import com.l2jmega.events.ArenaTask;
import com.l2jmega.events.CTF;
import com.l2jmega.events.TvT;
import com.l2jmega.gameserver.LoginServerThread;
import com.l2jmega.gameserver.data.PlayerNameTable;
import com.l2jmega.gameserver.data.sql.ClanTable;
import com.l2jmega.gameserver.model.CharSelectInfoPackage;
import com.l2jmega.gameserver.model.World;
import com.l2jmega.gameserver.model.actor.ai.CtrlIntention;
import com.l2jmega.gameserver.model.actor.instance.Player;
import com.l2jmega.gameserver.model.pledge.Clan;
import com.l2jmega.gameserver.network.serverpackets.ActionFailed;
import com.l2jmega.gameserver.network.serverpackets.ExShowScreenMessage;
import com.l2jmega.gameserver.network.serverpackets.L2GameServerPacket;
import com.l2jmega.gameserver.network.serverpackets.ServerClose;
import com.l2jmega.gameserver.LoginServerThread.SessionKey;

/**
 * Represents a client connected on Game Server
 * @author KenM
 */
public final class L2GameClient extends MMOClient<MMOConnection<L2GameClient>> implements Runnable
{
	protected static final Logger _log = Logger.getLogger(L2GameClient.class.getName());
	
	// === OFFLINE FARM POR CONTA (evita multi-char) ===
    private boolean _accountInOfflineMode = false;
    private String _offlineCharName = "";
    private long _offlineStartTime = 0;
	
	public static enum GameClientState
	{
		CONNECTED, // client has just connected
		AUTHED, // client has authed but doesnt has character attached to it yet
		ENTERING, // client is currently loading his Player instance, but didn't end
		IN_GAME // client has selected a char and is in game
	}
	
	public GameClientState _state;
	
	// Info
	private String _accountName;
	private SessionKey _sessionId;
	private Player _activeChar;
	private final ReentrantLock _activeCharLock = new ReentrantLock();
	
	@SuppressWarnings("unused")
	private boolean _isAuthedGG;
	private final long _connectionStartTime;
	private CharSelectInfoPackage[] _charSlotMapping = null;
	
	// floodprotectors
	private final long[] _floodProtectors = new long[FloodProtectors.Action.VALUES_LENGTH];
	
	// Task
	protected final ScheduledFuture<?> _autoSaveInDB;
	protected ScheduledFuture<?> _cleanupTask = null;
	
	public GameCrypt _crypt;
	private final ClientStats _stats;
	
	private boolean _isDetached = false;
	
	private final ArrayBlockingQueue<ReceivablePacket<L2GameClient>> _packetQueue;
	private final ReentrantLock _queueLock = new ReentrantLock();
	
	private static final String SELECT_DONATIONS = "SELECT purchase_id FROM donations WHERE player_id=?";
	private static final String DELETE_DONATIONS = "DELETE FROM donations WHERE player_id=?";
	private static final String DELETE_DONATIONS_PAYMENTS = "DELETE FROM donations_payments WHERE purchase_id IN(%s)";
	
	public L2GameClient(MMOConnection<L2GameClient> con)
	{
		super(con);
		_state = GameClientState.CONNECTED;
		_connectionStartTime = System.currentTimeMillis();
		_crypt = new GameCrypt();
		_stats = new ClientStats();
		_packetQueue = new ArrayBlockingQueue<>(Config.CLIENT_PACKET_QUEUE_SIZE);
		
		_autoSaveInDB = ThreadPool.scheduleAtFixedRate(new AutoSaveTask(), 300000L, 900000L);
	}
	
	public byte[] enableCrypt()
	{
		byte[] key = BlowFishKeygen.getRandomKey();
		_crypt.setKey(key);
		
		if (Hwid.isProtectionOn())
			key = Hwid.getKey(key);
		
		return key;
	}
	
	public GameClientState getState()
	{
		return _state;
	}
	
	public void setState(GameClientState pState)
	{
		if (_state != pState)
		{
			_state = pState;
			_packetQueue.clear();
		}
	}
	
	public ClientStats getStats()
	{
		return _stats;
	}
	
	public long getConnectionStartTime()
	{
		return _connectionStartTime;
	}
	
	@Override
	public boolean decrypt(ByteBuffer buf, int size)
	{
		_crypt.decrypt(buf.array(), buf.position(), size);
		return true;
	}
	
	@Override
	public boolean encrypt(final ByteBuffer buf, final int size)
	{
		_crypt.encrypt(buf.array(), buf.position(), size);
		buf.position(buf.position() + size);
		return true;
	}
	
	public Player getActiveChar()
    {
        return _activeChar;
    }

	public void setActiveChar(Player player)
	{
	    if (player != null)
	    {
	        AutofarmPlayerRoutine routine = player.getAutofarmRoutine();
	        if (routine != null && (player.isInOfflineMode() || player.isOffline() || _accountInOfflineMode))
	        {
	            routine.stop();
	            player.setAutofarmRoutine(null);
	            player.setAutoFarm(false);

	            player.getAI().setIntention(CtrlIntention.IDLE);
	            player.abortAttack();
	            player.abortCast();
	            player.setTarget(null);

	            _log.info("Autofarm DESATIVADO FORÇADO (Offline Farm) ao logar: " + player.getName());
	        }
	    }

	    _activeChar = player;

	    // Limpa flags de offline no novo player
	    if (player != null && (player.isInOfflineMode() || _accountInOfflineMode))
	    {
	        player.setIsInOfflineMode(false);
	        player.setOffline(false);
	        player.setAutoFarm(false);
	        _accountInOfflineMode = false;  // Limpa o flag da conta também
	    }
	}
	
	public ReentrantLock getActiveCharLock()
	{
		return _activeCharLock;
	}
	
	public long[] getFloodProtectors()
	{
		return _floodProtectors;
	}
	
	public void setGameGuardOk(boolean val)
	{
		_isAuthedGG = val;
	}
	
	public void setAccountName(String pAccountName)
	{
		_accountName = pAccountName;
	}
	
	public String getAccountName()
	{
		return _accountName;
	}
	
	public void setSessionId(SessionKey sk)
	{
		_sessionId = sk;
	}
	
	public SessionKey getSessionId()
	{
		return _sessionId;
	}
	
	public void sendPacket(L2GameServerPacket gsp)
	{
		if (_isDetached)
			return;
		
		getConnection().sendPacket(gsp);
		gsp.runImpl();
	}
	
	/**
	 * Method to handle character deletion
	 * @param charslot The slot to check.
	 * @return a byte: <li>-1: Error: No char was found for such charslot, caught exception, etc... <li>0: character is not member of any clan, proceed with deletion <li>1: character is member of a clan, but not clan leader <li>2: character is clan leader
	 */
	public byte markToDeleteChar(int charslot)
	{
		int objid = getObjectIdForSlot(charslot);
		
		if (objid < 0)
			return -1;
		
		try (Connection con = L2DatabaseFactory.getInstance().getConnection())
		{
			PreparedStatement statement = con.prepareStatement("SELECT clanId FROM characters WHERE obj_id=?");
			statement.setInt(1, objid);
			ResultSet rs = statement.executeQuery();
			
			rs.next();
			
			int clanId = rs.getInt(1);
			byte answer = 0;
			if (clanId != 0)
			{
				Clan clan = ClanTable.getInstance().getClan(clanId);
				
				if (clan == null)
					answer = 0; // jeezes!
				else if (clan.getLeaderId() == objid)
					answer = 2;
				else
					answer = 1;
			}
			
			rs.close();
			statement.close();
			
			// Setting delete time
			if (answer == 0)
			{
				if (Config.DELETE_DAYS == 0)
					deleteCharByObjId(objid);
				else
				{
					statement = con.prepareStatement("UPDATE characters SET deletetime=? WHERE obj_id=?");
					statement.setLong(1, System.currentTimeMillis() + Config.DELETE_DAYS * 86400000L);
					statement.setInt(2, objid);
					statement.execute();
					statement.close();
				}
			}
			
			return answer;
		}
		catch (Exception e)
		{
			if (Config.DEBUG)
				_log.log(Level.SEVERE, "Error updating delete time of character.", e);
			
			return -1;
		}
	}
	
	public void markRestoredChar(int charslot)
	{
		final int objid = getObjectIdForSlot(charslot);
		if (objid < 0)
			return;
		
		try (Connection con = L2DatabaseFactory.getInstance().getConnection())
		{
			PreparedStatement statement = con.prepareStatement("UPDATE characters SET deletetime=0 WHERE obj_id=?");
			statement.setInt(1, objid);
			statement.execute();
			statement.close();
		}
		catch (Exception e)
		{
			if (Config.DEBUG)
				_log.log(Level.SEVERE, "Error restoring character.", e);
		}
	}
	
	public static void deleteCharByObjId(int objid)
	{
		if (objid < 0)
			return;
		
		PlayerNameTable.getInstance().removePlayer(objid);
		
		try (Connection con = L2DatabaseFactory.getInstance().getConnection())
		{
			PreparedStatement statement;
			
			statement = con.prepareStatement("DELETE FROM character_friends WHERE char_id=? OR friend_id=?");
			statement.setInt(1, objid);
			statement.setInt(2, objid);
			statement.execute();
			statement.close();
			
			statement = con.prepareStatement("DELETE FROM character_hennas WHERE char_obj_id=?");
			statement.setInt(1, objid);
			statement.execute();
			statement.close();
			
			statement = con.prepareStatement("DELETE FROM character_macroses WHERE char_obj_id=?");
			statement.setInt(1, objid);
			statement.execute();
			statement.close();
			
			statement = con.prepareStatement("DELETE FROM character_quests WHERE charId=?");
			statement.setInt(1, objid);
			statement.execute();
			statement.close();
			
			statement = con.prepareStatement("DELETE FROM character_recipebook WHERE char_id=?");
			statement.setInt(1, objid);
			statement.execute();
			statement.close();
			
			statement = con.prepareStatement("DELETE FROM character_shortcuts WHERE char_obj_id=?");
			statement.setInt(1, objid);
			statement.execute();
			statement.close();
			
			statement = con.prepareStatement("DELETE FROM character_skills WHERE char_obj_id=?");
			statement.setInt(1, objid);
			statement.execute();
			statement.close();
			
			statement = con.prepareStatement("DELETE FROM character_skills_save WHERE char_obj_id=?");
			statement.setInt(1, objid);
			statement.execute();
			statement.close();
			
			statement = con.prepareStatement("DELETE FROM character_subclasses WHERE char_obj_id=?");
			statement.setInt(1, objid);
			statement.execute();
			statement.close();
			
			statement = con.prepareStatement("DELETE FROM heroes WHERE char_id=?");
			statement.setInt(1, objid);
			statement.execute();
			statement.close();
			
			statement = con.prepareStatement("DELETE FROM olympiad_nobles WHERE char_id=?");
			statement.setInt(1, objid);
			statement.execute();
			statement.close();
			
			statement = con.prepareStatement("DELETE FROM seven_signs WHERE char_obj_id=?");
			statement.setInt(1, objid);
			statement.execute();
			statement.close();
			
			statement = con.prepareStatement("DELETE FROM pets WHERE item_obj_id IN (SELECT object_id FROM items WHERE items.owner_id=?)");
			statement.setInt(1, objid);
			statement.execute();
			statement.close();
			
			statement = con.prepareStatement("DELETE FROM augmentations WHERE item_id IN (SELECT object_id FROM items WHERE items.owner_id=?)");
			statement.setInt(1, objid);
			statement.execute();
			statement.close();
			
			statement = con.prepareStatement("DELETE FROM items WHERE owner_id=?");
			statement.setInt(1, objid);
			statement.execute();
			statement.close();
			
			statement = con.prepareStatement("DELETE FROM character_raid_points WHERE char_id=?");
			statement.setInt(1, objid);
			statement.execute();
			statement.close();
			
			statement = con.prepareStatement("DELETE FROM characters WHERE obj_Id=?");
			statement.setInt(1, objid);
			statement.execute();
			statement.close();
			
			deleteDonations(con, objid);
		}
		catch (Exception e)
		{
			if (Config.DEBUG)
				_log.log(Level.SEVERE, "Error deleting character.", e);
		}
	}
	
	private static void deleteDonations(Connection con, int objectId) throws SQLException
	{
		if (!Config.DONATION_CLEAR_CHAR)
			return;

		final List<Integer> purchaseIds = new ArrayList<>();
		try (PreparedStatement ps = con.prepareStatement(SELECT_DONATIONS))
		{
			ps.setInt(1, objectId);

			try (ResultSet rs = ps.executeQuery())
			{
				while (rs.next())
					purchaseIds.add(rs.getInt("purchase_id"));
			}
		}

		if (!purchaseIds.isEmpty())
		{
			final String placeholders = String.join(",", Collections.nCopies(purchaseIds.size(), "?"));
			final String sql = String.format(DELETE_DONATIONS_PAYMENTS, placeholders);

			try (PreparedStatement ps = con.prepareStatement(sql))
			{
				for (int i = 0; i < purchaseIds.size(); i++)
					ps.setInt(i + 1, purchaseIds.get(i));

				ps.execute();
			}
		}

		try (PreparedStatement ps = con.prepareStatement(DELETE_DONATIONS))
		{
			ps.setInt(1, objectId);
			ps.execute();
		}
	}
	
	public Player loadCharFromDisk(int slot)
	{
		final int objectId = getObjectIdForSlot(slot);
		if (objectId < 0)
			return null;
		
		Player player = World.getInstance().getPlayer(objectId);
		if (player != null)
		{
			// exploit prevention, should not happens in normal way
			_log.severe("Attempt of double login: " + player.getName() + "(" + objectId + ") " + getAccountName());
			
			if (player.getClient() != null)
				player.getClient().closeNow();
			else
				player.deleteMe();
			
			return null;
		}
		
		player = Player.restore(objectId);
		if (player != null)
		{
			player.setRunning(); // running is default
			player.standUp(); // standing is default
			
			player.setOnlineStatus(true, false);
			World.getInstance().addPlayer(player);
		}
		else
			_log.severe("L2GameClient: could not restore in slot: " + slot);
		
		return player;
	}
	
	/**
	 * @param chars
	 */
	public void setCharSelection(CharSelectInfoPackage[] chars)
	{
		_charSlotMapping = chars;
	}
	
	public CharSelectInfoPackage getCharSelection(int charslot)
	{
		if ((_charSlotMapping == null) || (charslot < 0) || (charslot >= _charSlotMapping.length))
			return null;
		
		return _charSlotMapping[charslot];
	}
	
	public void close(L2GameServerPacket gsp)
	{
		getConnection().close(gsp);
	}
	
	/**
	 * @param charslot
	 * @return
	 */
	private int getObjectIdForSlot(int charslot)
	{
		final CharSelectInfoPackage info = getCharSelection(charslot);
		if (info == null)
		{
			_log.warning(toString() + " tried to delete Character in slot " + charslot + " but no characters exits at that slot.");
			return -1;
		}
		return info.getObjectId();
	}
	
	@Override
	protected void onForcedDisconnection()
	{
		if (Config.DEBUG)
			_log.fine("Client " + toString() + " disconnected abnormally.");
	}
	
	@Override
	protected void onDisconnection()
	{
		// no long running tasks here, do it async
		try
		{
			ThreadPool.execute(new DisconnectTask());
		}
		catch (RejectedExecutionException e)
		{
			// server is closing
		}
	}
	
	/**
	 * Close client connection with {@link ServerClose} packet
	 */
	
	
	public void closeNow()
	{
	    _log.info("closeNow() chamado para conta: " + (_accountName != null ? _accountName : "NULL"));

	    if (isAccountInOfflineMode())
	    {
	        _log.warning("closeNow() BLOQUEADO POR isAccountInOfflineMode() = true — CONTA: " + _accountName);
	        _log.warning(">>> Isso impede o kick do offline farm! APAGUE esse bloco!");
	        return; // ← SE ESSE LOG APARECER, É AQUI QUE TÁ O PROBLEMA
	    }

	    _isDetached = true;
	    close(ServerClose.STATIC_PACKET);

	    synchronized (this)
	    {
	        if (_cleanupTask != null)
	            cancelCleanup();

	        _cleanupTask = ThreadPool.schedule(new CleanupTask(), 0);
	    }
	}
	
	/**
	 * Produces the best possible string representation of this client.
	 */
	@Override
	public String toString()
	{
		try
		{
			final InetAddress address = getConnection().getInetAddress();
			switch (getState())
			{
				case CONNECTED:
					return "[IP: " + (address == null ? "disconnected" : address.getHostAddress()) + "]";
				case AUTHED:
					return "[Account: " + getAccountName() + " - IP: " + (address == null ? "disconnected" : address.getHostAddress()) + "]";
				case ENTERING:
				case IN_GAME:
					return "[Character: " + (getActiveChar() == null ? "disconnected" : getActiveChar().getName()) + " - Account: " + getAccountName() + " - IP: " + (address == null ? "disconnected" : address.getHostAddress()) + "]";
				default:
					throw new IllegalStateException("Missing state on switch");
			}
		}
		catch (NullPointerException e)
		{
			return "[Character read failed due to disconnect]";
		}
	}
	
	protected class DisconnectTask implements Runnable
	{
		/**
		 * @see java.lang.Runnable#run()
		 */
		@Override
		public void run()
		{
			boolean fast = true;
			
			try
			{
				
				Player player = getActiveChar();
				if (player != null) // this should only happen on connection loss
				{
					if (player.isArenaProtection())
					{
						player.setXYZ(ArenaTask.loc1x(), ArenaTask.loc1y(), ArenaTask.loc1z());
						if (player.isInArenaEvent())
						{
							player.getAppearance().setTitleColor(player._originalTitleColorTournament);
							player.setTitle(player._originalTitleTournament);
							player.broadcastUserInfo();
							player.broadcastTitleInfo();
						}
					}
					
					if (player.isWindowActive())
						player.setXYZ(81256, 149192, -3464);
					
					if (player._inEventTvT)
						TvT.onDisconnect(player);
					
					if (player._inEventCTF)
						CTF.onDisconnect(player);
					
					if ((player.isInStoreMode() && Config.OFFLINE_TRADE_ENABLE) || (player.isCrafting() && Config.OFFLINE_CRAFT_ENABLE))
					{
						player.leaveParty();
						if (Config.OFFLINE_SET_NAME_COLOR)
						{
							player.getAppearance().setNameColor(Config.OFFLINE_NAME_COLOR);
							player.broadcastUserInfo();
						}
						return;
					}
					
					// Decrease boxes number
					if (player._active_boxes != -1)
						player.decreaseBoxes();
					
				}
				
				if (getActiveChar() != null && !isDetached())
				{
					setDetached(true);
					fast = !getActiveChar().isInCombat() && !getActiveChar().isLocked();
				}
				cleanMe(fast);
			}
			catch (Exception e1)
			{
				if (Config.DEBUG)
					_log.log(Level.WARNING, "error while disconnecting client", e1);
			}
		}
	}
	
	public void cleanMe(boolean fast)
	{
		try
		{
			synchronized (this)
			{
				if (_cleanupTask == null)
					_cleanupTask = ThreadPool.schedule(new CleanupTask(), fast ? 5 : 15000L);
			}
		}
		catch (Exception e1)
		{
			_log.log(Level.WARNING, "Error during cleanup.", e1);
		}
	}
	
	protected class CleanupTask implements Runnable
	{
		/**
		 * @see java.lang.Runnable#run()
		 */
		@Override
		public void run()
		{
			try
			{
				// we are going to manually save the char below thus we can force the cancel
				if (_autoSaveInDB != null)
					_autoSaveInDB.cancel(true);
				
				Player player = getActiveChar();
				if (player != null) // this should only happen on connection loss
				{
					if (player.isArenaProtection())
					{
						player.setXYZ(ArenaTask.loc1x(), ArenaTask.loc1y(), ArenaTask.loc1z());
						if (player.isInArenaEvent())
						{
							player.getAppearance().setTitleColor(player._originalTitleColorTournament);
							player.setTitle(player._originalTitleTournament);
							player.broadcastUserInfo();
							player.broadcastTitleInfo();
						}
					}
					
					if (player.isWindowActive())
						player.setXYZ(81256, 149192, -3464);
					
					if (player._inEventTvT)
						TvT.onDisconnect(player);
					
					if (player._inEventCTF)
						CTF.onDisconnect(player);
					
					// Decrease boxes number
					if (player._active_boxes != -1)
						player.decreaseBoxes();
					
				}
				
				if (getActiveChar() != null) // this should only happen on connection loss
				{
					if (getActiveChar().isLocked())
						_log.log(Level.WARNING, getActiveChar().getName() + " is still performing subclass actions during disconnect.");
					
					// prevent closing again
					getActiveChar().setClient(null);
					
					if (getActiveChar().isOnline())
						getActiveChar().deleteMe();
				}
				setActiveChar(null);
			}
			catch (Exception e1)
			{
				_log.log(Level.WARNING, "Error while cleanup client.", e1);
			}
			finally
			{
				LoginServerThread.getInstance().sendLogout(getAccountName());
			}
		}
	}
	
	protected class AutoSaveTask implements Runnable
	{
		@Override
		public void run()
		{
			try
			{
				if (getActiveChar() != null && getActiveChar().isOnline())
				{
					getActiveChar().store();
					
					if (getActiveChar().getPet() != null)
						getActiveChar().getPet().store();
				}
			}
			catch (Exception e)
			{
				_log.log(Level.SEVERE, "Error on AutoSaveTask.", e);
			}
		}
	}
	
	/**
	 * @return false if client can receive packets. True if detached, or flood detected, or queue overflow detected and queue still not empty.
	 */
	public boolean dropPacket()
	{
		if (_isDetached) // detached clients can't receive any packets
			return true;
		
		// flood protection
		if (getStats().countPacket(_packetQueue.size()))
		{
			sendPacket(ActionFailed.STATIC_PACKET);
			return true;
		}
		
		return getStats().dropPacket();
	}
	
	/**
	 * Counts buffer underflow exceptions.
	 */
	public void onBufferUnderflow()
	{
		if (getStats().countUnderflowException())
		{
			if (Config.DEBUG)
				_log.severe("Client " + toString() + " - Disconnected: Too many buffer underflow exceptions.");
			
			closeNow();
			return;
		}
		if (_state == GameClientState.CONNECTED) // in CONNECTED state kick client immediately
		{
			if (Config.PACKET_HANDLER_DEBUG)
				_log.severe("Client " + toString() + " - Disconnected, too many buffer underflows in non-authed state.");
			closeNow();
		}
	}
	
	/**
	 * Counts unknown packets
	 */
	public void onUnknownPacket()
	{
		if (getStats().countUnknownPacket())
		{
			if (Config.DEBUG)
				_log.severe("Client " + toString() + " - Disconnected: Too many unknown packets.");
			
			closeNow();
			return;
		}
		if (_state == GameClientState.CONNECTED) // in CONNECTED state kick client immediately
		{
			if (Config.PACKET_HANDLER_DEBUG)
				_log.severe("Client " + toString() + " - Disconnected, too many unknown packets in non-authed state.");
			closeNow();
		}
	}
	
	/**
	 * Add packet to the queue and start worker thread if needed
	 * @param packet The packet to execute.
	 */
	public void execute(ReceivablePacket<L2GameClient> packet)
	{
		if (getStats().countFloods())
		{
			if (Config.DEBUG)
				_log.severe("Client " + toString() + " - Disconnected, too many floods:" + getStats().longFloods + " long and " + getStats().shortFloods + " short.");
			
			closeNow();
			return;
		}
		
		if (!_packetQueue.offer(packet))
		{
			if (getStats().countQueueOverflow())
			{
				if (Config.DEBUG)
					_log.severe("Client " + toString() + " - Disconnected, too many queue overflows.");
				
				closeNow();
			}
			else
				sendPacket(ActionFailed.STATIC_PACKET);
			
			return;
		}
		
		if (_queueLock.isLocked()) // already processing
			return;
		
		try
		{
			if (_state == GameClientState.CONNECTED && getStats().processedPackets > 3)
			{
				if (Config.PACKET_HANDLER_DEBUG)
					_log.severe("Client " + toString() + " - Disconnected, too many packets in non-authed state.");
				
				closeNow();
				return;
			}
			
			ThreadPool.execute(this);
		}
		catch (RejectedExecutionException e)
		{
		}
	}
	
	@Override
	public void run()
	{
		if (!_queueLock.tryLock())
			return;
		
		try
		{
			int count = 0;
			ReceivablePacket<L2GameClient> packet;
			while (true)
			{
				packet = _packetQueue.poll();
				if (packet == null) // queue is empty
					return;
				
				if (_isDetached) // clear queue immediately after detach
				{
					_packetQueue.clear();
					return;
				}
				
				try
				{
					packet.run();
				}
				catch (Exception e)
				{
					if (Config.DEBUG)
						_log.severe("Exception during execution " + packet.getClass().getSimpleName() + ", client: " + toString() + "," + e.getMessage());
				}
				
				count++;
				if (getStats().countBurst(count))
					return;
			}
		}
		finally
		{
			_queueLock.unlock();
		}
	}
	
	private boolean cancelCleanup()
	{
		final Future<?> task = _cleanupTask;
		if (task != null)
		{
			_cleanupTask = null;
			return task.cancel(true);
		}
		return false;
	}
	
	// HWID
	private String _playerName = "";
	private String _loginName = "";
	private int _playerId = 0;
	private String _hwid = "";
	private int revision = 0;
	
	public final String getPlayerName()
	{
		return _playerName;
	}
	
	public void setPlayerName(String name)
	{
		_playerName = name;
	}
	
	public void setPlayerId(int plId)
	{
		_playerId = plId;
	}
	
	public int getPlayerId()
	{
		return _playerId;
	}
	
	public final String getHWID()
	{
		return _hwid;
	}
	
	public void setAccountInOfflineMode(boolean mode, String charName)
	{
	    _accountInOfflineMode = mode;
	    _offlineCharName = mode ? charName : "";
	    _offlineStartTime = mode ? System.currentTimeMillis() : 0;

	    saveOfflineStatusToDB(mode, _offlineCharName);
	    updateOfflineFarmStatusInDB(mode);
	}

    public boolean isAccountInOfflineMode()
    {
        return _accountInOfflineMode;
    }

    public void closeOffline()
    {
        Player player = getActiveChar();
        if (player == null || !player.isOnline())
            return;

        try
        {
            // Marca conta como offline farm
            _accountInOfflineMode = true;
            _offlineCharName = player.getName();
            _offlineStartTime = System.currentTimeMillis();
            saveOfflineStatusToDB(true, player.getName());

            player.setOffline(true);
            player.setIsInOfflineMode(true);
            player.setOnlineStatus(false, false);

            player.leaveParty();
            player.sendMessage("§aOffline Farm ativado com sucesso!");
            player.sendPacket(new ExShowScreenMessage("OFFLINE FARM ATIVADO!", 10000, ExShowScreenMessage.SMPOS.TOP_CENTER, true));

            player.getAppearance().setNameColor(0xFFFFFF);

            player.setAutoFarm(true);

            // ESSAS 3 LINHAS SÃO OBRIGATÓRIAS
            player.setClient(null);
            World.getInstance().removePlayer(player);
            World.getInstance().addPlayer(player);  // re-adiciona como "bot"

            ThreadPool.schedule(() -> {
                if (player != null && player.isInOfflineMode() && player.getClient() == null)
                {
                    player.startAutofarmIfOffline();
                    player.getAI().setIntention(CtrlIntention.ACTIVE);
                }
            }, 3000);

            // APENAS desconecta o cliente — NUNCA sendLogout()
            setDetached(true);
            close(ServerClose.STATIC_PACKET);

            _log.info("Offline Farm ativado: " + player.getName() + " (conta: " + getAccountName() + ")");
        }
        catch (Throwable t)
        {
            _log.severe("ERRO CRÍTICO no closeOffline() - Player: " + player.getName());
            t.printStackTrace();
        }
    }

    public String getOfflineCharName()
    {
        return _offlineCharName;
    }

    // Método para salvar no banco
    private void saveOfflineStatusToDB(boolean mode, String charName)
    {
        ThreadPool.execute(() -> {
            try (Connection con = L2DatabaseFactory.getInstance().getConnection();
                 PreparedStatement ps = con.prepareStatement(
                     "UPDATE accounts SET offline_mode=?, offline_char_name=?, offline_start_time=? WHERE login=?"))
            {
                ps.setInt(1, mode ? 1 : 0);
                ps.setString(2, mode ? charName : null);
                ps.setLong(3, mode ? System.currentTimeMillis() : 0);
                ps.setString(4, getAccountName());
                ps.executeUpdate();
            }
            catch (Exception e)
            {
                _log.warning("Erro ao salvar Offline Farm: " + e);
            }
        });
    }

    public void updateOfflineFarmStatusInDB(boolean status)
    {
        ThreadPool.execute(() -> {
            try (Connection con = L2DatabaseFactory.getInstance().getConnection();
                 PreparedStatement ps = con.prepareStatement(
                     "UPDATE accounts SET offline_mode=?, offline_char_name=? WHERE login=?"))
            {
                ps.setInt(1, status ? 1 : 0);
                ps.setString(2, status ? getActiveChar().getName() : null);
                ps.setString(3, getAccountName());
                ps.executeUpdate();
            }
            catch (Exception e)
            {
                _log.warning("Failed to update offline farm status: " + e);
            }
        });
    }

    public void setDetached(boolean b)
    {
        _isDetached = b;
    }

    public boolean isDetached()
    {
        return _isDetached;
    }
	
	public void setHWID(String hwid)
	{
		_hwid = hwid;
	}
	
	public void setRevision(int revision)
	{
		this.revision = revision;
	}
	
	public int getRevision()
	{
		return this.revision;
	}
	
	public final String getLoginName()
	{
		return _loginName;
	}
	
	public void setLoginName(String name)
	{
		_loginName = name;
	}
	

	// Adicione este método novo na classe L2GameClient (qualquer lugar dentro da classe)
	private void closeNowForce()
	{
	    if (getConnection() != null)
	    {
	        try
	        {
	            getConnection().getClient().closeNow();
	            getConnection().close((L2GameServerPacket)null);
	        }
	        catch (Throwable ignored) { }
	    }
	}
	
	
}