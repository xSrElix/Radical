package com.l2jmega.gameserver.network.clientpackets;

import java.util.ArrayList;
import java.util.List;

import com.l2jmega.Config;
import com.l2jmega.gameserver.model.L2Augmentation;
import com.l2jmega.gameserver.model.actor.Npc;
import com.l2jmega.gameserver.model.actor.instance.Player;
import com.l2jmega.gameserver.model.item.instance.ItemInstance;
import com.l2jmega.gameserver.model.itemcontainer.PcInventory;
import com.l2jmega.gameserver.model.multisell.Entry;
import com.l2jmega.gameserver.model.multisell.Ingredient;
import com.l2jmega.gameserver.model.multisell.PreparedListContainer;
import com.l2jmega.gameserver.network.FloodProtectors;
import com.l2jmega.gameserver.network.FloodProtectors.Action;
import com.l2jmega.gameserver.network.SystemMessageId;
import com.l2jmega.gameserver.network.serverpackets.ItemList;
import com.l2jmega.gameserver.network.serverpackets.StatusUpdate;
import com.l2jmega.gameserver.network.serverpackets.SystemMessage;

public class MultiSellChoose extends L2GameClientPacket
{
	private static final int CLAN_REPUTATION = 65336;
	private static final int PC_BANG_POINTS = 65436;
	
	private int _listId;
	private int _entryId;
	private int _amount;
	
	@Override
	protected void readImpl()
	{
		_listId = readD();
		_entryId = readD();
		_amount = readD();
	}
	
	@Override
	public void runImpl()
	{
		final Player player = getClient().getActiveChar();
		if (player == null)
			return;
		
		if (!FloodProtectors.performAction(getClient(), Action.MULTISELL))
		{
			player.setMultiSell(null);
			return;
		}
		
		if (player.isInStoreMode() || player.isCrafting() || player.getActiveTradeList() != null)
		{
			player.setMultiSell(null);
			return;
		}
		
		if (_amount < 1 || _amount > 9999)
		{
			player.setMultiSell(null);
			return;
		}
		
		final PreparedListContainer list = player.getMultiSell();
		if (list == null || list.getId() != _listId)
		{
			player.setMultiSell(null);
			return;
		}
		
		final Npc npc = player.getCurrentFolkNPC();
		if ((npc != null && !list.isNpcAllowed(npc.getNpcId())) || (npc == null && list.isNpcOnly()))
		{
			player.setMultiSell(null);
			return;
		}
		
		if (npc != null && !npc.canInteract(player))
		{
			player.setMultiSell(null);
			return;
		}
		
		final PcInventory inv = player.getInventory();
		
		for (Entry entry : list.getEntries())
		{
			if (entry.getId() == _entryId)
			{
				if (!entry.isStackable() && _amount > 1)
				{
					player.setMultiSell(null);
					return;
				}
				
				long slots = 0;
				long weight = 0;
				for (Ingredient e : entry.getProducts())
				{
					if (e.getItemId() < 0)
						continue;
					
					if (e.getItemCount() <= 0)
					{
						player.setMultiSell(null);
						return;
					}
					
					final long totalProductCount = (long) e.getItemCount() * _amount;
					if (totalProductCount > Integer.MAX_VALUE || totalProductCount <= 0)
					{
						player.sendPacket(SystemMessageId.YOU_HAVE_EXCEEDED_QUANTITY_THAT_CAN_BE_INPUTTED);
						return;
					}
					
					if (!e.isStackable())
						slots += totalProductCount;
					else if (player.getInventory().getItemByItemId(e.getItemId()) == null)
						slots++;
					
					weight += totalProductCount * e.getWeight();
				}
				
				if (slots > Integer.MAX_VALUE || slots < 0 || !inv.validateCapacity((int) slots))
				{
					player.sendPacket(SystemMessageId.WEIGHT_LIMIT_EXCEEDED);
					return;
				}
				
				if (weight > Integer.MAX_VALUE || weight < 0 || !inv.validateWeight((int) weight))
				{
					player.sendPacket(SystemMessageId.WEIGHT_LIMIT_EXCEEDED);
					return;
				}
				
				List<Ingredient> ingredientsList = new ArrayList<>(entry.getIngredients().size());
				boolean newIng;
				
				for (Ingredient e : entry.getIngredients())
				{
					if (e.getItemCount() <= 0)
					{
						player.setMultiSell(null);
						return;
					}
					
					newIng = true;
					for (int i = ingredientsList.size(); --i >= 0;)
					{
						Ingredient ex = ingredientsList.get(i);
						if (ex.getItemId() == e.getItemId() && ex.getEnchantLevel() == e.getEnchantLevel())
						{
							long totalCount = (long) ex.getItemCount() + e.getItemCount();
							if (totalCount > Integer.MAX_VALUE || totalCount <= 0)
							{
								player.sendPacket(SystemMessageId.YOU_HAVE_EXCEEDED_QUANTITY_THAT_CAN_BE_INPUTTED);
								return;
							}
							
							final Ingredient ing = ex.getCopy();
							ing.setItemCount((int) totalCount);
							ingredientsList.set(i, ing);
							
							newIng = false;
							break;
						}
					}
					
					if (newIng)
						ingredientsList.add(e);
				}
				
				for (Ingredient e : ingredientsList)
				{
					final long requiredTotal = (long) e.getItemCount() * _amount;
					if (requiredTotal > Integer.MAX_VALUE || requiredTotal <= 0)
					{
						player.sendPacket(SystemMessageId.YOU_HAVE_EXCEEDED_QUANTITY_THAT_CAN_BE_INPUTTED);
						return;
					}
					
					if (e.getItemId() == CLAN_REPUTATION)
					{
						if (player.getClan() == null)
						{
							player.sendPacket(SystemMessageId.YOU_ARE_NOT_A_CLAN_MEMBER);
							return;
						}
						
						if (!player.isClanLeader())
						{
							player.sendPacket(SystemMessageId.ONLY_THE_CLAN_LEADER_IS_ENABLED);
							return;
						}
						
						if (player.getClan().getReputationScore() < (int) requiredTotal)
						{
							player.sendPacket(SystemMessageId.THE_CLAN_REPUTATION_SCORE_IS_TOO_LOW);
							return;
						}
					}
					else if (e.getItemId() == PC_BANG_POINTS && (int) requiredTotal > player.getPcBangScore())
					{
						player.sendPacket(new SystemMessage(SystemMessageId.NOT_ENOUGH_ITEMS));
						return;
					}
					else if (e.getItemId() != CLAN_REPUTATION && e.getItemId() != PC_BANG_POINTS)
					{
						final int needed = (Config.ALT_BLACKSMITH_USE_RECIPES || !e.getMaintainIngredient()) ? (int) requiredTotal : e.getItemCount();
						if (inv.getInventoryItemCount(e.getItemId(), list.getMaintainEnchantment() ? e.getEnchantLevel() : -1, false) < needed)
						{
							player.sendPacket(SystemMessageId.NOT_ENOUGH_ITEMS);
							return;
						}
					}
				}
				
				List<L2Augmentation> augmentation = new ArrayList<>();
				
				for (Ingredient e : entry.getIngredients())
				{
					final int totalAmount = e.getItemCount() * _amount;
					
					if (e.getItemId() == CLAN_REPUTATION)
					{
						player.getClan().takeReputationScore(totalAmount);
						player.sendPacket(SystemMessage.getSystemMessage(SystemMessageId.S1_DEDUCTED_FROM_CLAN_REP).addNumber(totalAmount));
					}
					else if (e.getItemId() == PC_BANG_POINTS)
					{
						player.reducePcBangScore(totalAmount);
						player.sendPacket(new SystemMessage(SystemMessageId.USING_S1_PCPOINT).addNumber(totalAmount));
					}
					else
					{
						ItemInstance itemToTake = inv.getItemByItemId(e.getItemId());
						if (itemToTake == null)
						{
							player.setMultiSell(null);
							return;
						}
						
						if (Config.ALT_BLACKSMITH_USE_RECIPES || !e.getMaintainIngredient())
						{
							if (itemToTake.isStackable())
							{
								if (!player.destroyItem("Multisell", itemToTake.getObjectId(), totalAmount, player.getTarget(), true))
								{
									player.setMultiSell(null);
									return;
								}
							}
							else
							{
								if (list.getMaintainEnchantment())
								{
									ItemInstance[] inventoryContents = inv.getAllItemsByItemId(e.getItemId(), e.getEnchantLevel(), false);
									if (inventoryContents.length < totalAmount)
									{
										player.setMultiSell(null);
										return;
									}
									
									for (int i = 0; i < totalAmount; i++)
									{
										if (inventoryContents[i].isAugmented())
											augmentation.add(inventoryContents[i].getAugmentation());
										
										if (!player.destroyItem("Multisell", inventoryContents[i].getObjectId(), 1, player.getTarget(), true))
										{
											player.setMultiSell(null);
											return;
										}
									}
								}
								else
								{
									for (int i = 1; i <= totalAmount; i++)
									{
										ItemInstance[] inventoryContents = inv.getAllItemsByItemId(e.getItemId(), false);
										if (inventoryContents.length == 0)
										{
											player.setMultiSell(null);
											return;
										}
										
										itemToTake = inventoryContents[0];
										if (itemToTake.getEnchantLevel() > 0)
										{
											for (ItemInstance item : inventoryContents)
											{
												if (item.getEnchantLevel() < itemToTake.getEnchantLevel())
												{
													itemToTake = item;
													if (itemToTake.getEnchantLevel() == 0)
														break;
												}
											}
										}
										
										if (!player.destroyItem("Multisell", itemToTake.getObjectId(), 1, player.getTarget(), true))
										{
											player.setMultiSell(null);
											return;
										}
									}
								}
							}
						}
					}
				}
				
				for (Ingredient e : entry.getProducts())
				{
					final int totalProduct = e.getItemCount() * _amount;
					
					if (e.getItemId() == CLAN_REPUTATION)
						player.getClan().addReputationScore(totalProduct);
					else
					{
						if (e.isStackable())
							inv.addItem("Multisell", e.getItemId(), totalProduct, player, player.getTarget());
						else
						{
							for (int i = 0; i < totalProduct; i++)
							{
								ItemInstance product = inv.addItem("Multisell", e.getItemId(), 1, player, player.getTarget());
								if (product != null && list.getMaintainEnchantment())
								{
									if (i < augmentation.size())
										product.setAugmentation(new L2Augmentation(augmentation.get(i).getAugmentationId(), augmentation.get(i).getSkill()));
									
									product.setEnchantLevel(e.getEnchantLevel());
									product.updateDatabase();
								}
							}
						}
						
						SystemMessage sm;
						if (totalProduct > 1)
							sm = SystemMessage.getSystemMessage(SystemMessageId.EARNED_S2_S1_S).addItemName(e.getItemId()).addNumber(totalProduct);
						else
						{
if (list.getMaintainEnchantment() && e.getEnchantLevel() > 0)
sm = SystemMessage.getSystemMessage(SystemMessageId.ACQUIRED_S1_S2).addNumber(e.getEnchantLevel()).addItemName(e.getItemId());
else
sm = SystemMessage.getSystemMessage(SystemMessageId.EARNED_ITEM_S1).addItemName(e.getItemId());
}
player.sendPacket(sm);
}
}
player.sendPacket(new ItemList(player, false));
player.sendPacket(SystemMessageId.SUCCESSFULLY_TRADED_WITH_NPC);
StatusUpdate su = new StatusUpdate(player);
su.addAttribute(StatusUpdate.CUR_LOAD, player.getCurrentLoad());
player.sendPacket(su);
if (npc != null && npc.getCastle() != null && entry.getTaxAmount() > 0)
{
final long tax = (long) entry.getTaxAmount() * _amount;
if (tax > 0 && tax <= Integer.MAX_VALUE)
npc.getCastle().addToTreasury((int) tax);
}
break;
}
}
}
}