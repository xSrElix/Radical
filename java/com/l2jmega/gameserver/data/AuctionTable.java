/*
 * This program is free software: you can redistribute it and/or modify it under
 * the terms of the GNU General Public License as published by the Free Software
 * Foundation, either version 3 of the License, or (at your option) any later
 * version.
 * 
 * This program is distributed in the hope that it will be useful, but WITHOUT
 * ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS
 * FOR A PARTICULAR PURPOSE. See the GNU General Public License for more
 * details.
 * 
 * You should have received a copy of the GNU General Public License along with
 * this program. If not, see <http://www.gnu.org/licenses/>.
 */
package com.l2jmega.gameserver.data;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Logger;

import com.l2jmega.L2DatabaseFactory;
import com.l2jmega.gameserver.auction.AuctionItem;

public class AuctionTable
{
	private static Logger log = Logger.getLogger(AuctionTable.class.getName());
	
	private final List<AuctionItem> items;
	private final AtomicInteger maxId;
	
	public static AuctionTable getInstance()
	{
		return SingletonHolder._instance;
	}
	
	protected AuctionTable()
	{
		items = new CopyOnWriteArrayList<>();
		maxId = new AtomicInteger(0);
		
		load();
	}
	
	private void load()
	{
		try (Connection con = L2DatabaseFactory.getInstance().getConnection();
		     PreparedStatement stm = con.prepareStatement("SELECT * FROM auction_table");
		     ResultSet rset = stm.executeQuery())
		{
			while (rset.next())
			{
				int auctionId = rset.getInt("auctionid");
				int ownerId = rset.getInt("ownerid");
				int itemId = rset.getInt("itemid");
				int count = rset.getInt("count");
				int enchant = rset.getInt("enchant");
				int costId = rset.getInt("costid");
				int costCount = rset.getInt("costcount");
				int augmentationId = rset.getInt("augmentation_id");

				items.add(new AuctionItem(auctionId, ownerId, itemId, count, enchant, costId, costCount, augmentationId));

				if (auctionId > maxId.get())
					maxId.set(auctionId);
			}
		}
		catch (Exception e)
		{
			e.printStackTrace();
		}

		log.info("AuctionTable: Loaded " + items.size() + " items.");
	}

	public void addItem(AuctionItem item)
	{
		items.add(item);

		try (Connection con = L2DatabaseFactory.getInstance().getConnection();
		     PreparedStatement stm = con.prepareStatement("INSERT INTO auction_table VALUES (?,?,?,?,?,?,?,?)"))
		{
			stm.setInt(1, item.getAuctionId());
			stm.setInt(2, item.getOwnerId());
			stm.setInt(3, item.getItemId());
			stm.setInt(4, item.getCount());
			stm.setInt(5, item.getEnchant());
			stm.setInt(6, item.getCostId());
			stm.setInt(7, item.getCostCount());
			stm.setInt(8, item.getAugmentationId());

			stm.execute();
		}
		catch (Exception e)
		{
			e.printStackTrace();
		}
	}

	public void deleteItem(AuctionItem item)
	{
		items.remove(item);

		try (Connection con = L2DatabaseFactory.getInstance().getConnection();
		     PreparedStatement stm = con.prepareStatement("DELETE FROM auction_table WHERE auctionid=?"))
		{
			stm.setInt(1, item.getAuctionId());
			stm.execute();
		}
		catch (Exception e)
		{
			e.printStackTrace();
		}
	}

	public synchronized AuctionItem removeItemIfPresent(int auctionId, int expectedOwnerId)
	{
		for (AuctionItem item : items)
		{
			if (item.getAuctionId() == auctionId)
			{
				if (expectedOwnerId > 0 && item.getOwnerId() != expectedOwnerId)
					return null;
				items.remove(item);
				try (Connection con = L2DatabaseFactory.getInstance().getConnection();
				     PreparedStatement stm = con.prepareStatement("DELETE FROM auction_table WHERE auctionid=?"))
				{
					stm.setInt(1, item.getAuctionId());
					stm.execute();
				}
				catch (Exception e)
				{
					e.printStackTrace();
				}
				return item;
			}
		}
		return null;
	}
	
	public AuctionItem getItem(int auctionId)
	{
		for (AuctionItem item : items)
		{
			if (item.getAuctionId() == auctionId)
				return item;
		}
		return null;
	}
	
	public List<AuctionItem> getItems()
	{
		return items;
	}
	
	public int getNextAuctionId()
	{
		return maxId.incrementAndGet();
	}
	
	private static class SingletonHolder
	{
		protected static final AuctionTable _instance = new AuctionTable();
	}
}