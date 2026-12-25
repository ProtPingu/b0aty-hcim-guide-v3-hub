package com.b0atyguide.bank;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.b0atyguide.data.Step;
import com.google.gson.Gson;
import java.util.Collections;
import java.util.Map;
import org.junit.Test;

public class ShopAmountTest
{
	@Test
	public void aBuyOptionSaysHowMany()
	{
		assertEquals(50, ShopOverlay.amount("Buy 50"));
		assertEquals(1, ShopOverlay.amount("Buy-1"));
		assertEquals(0, ShopOverlay.amount("Value"));
		assertEquals(0, ShopOverlay.amount(null));
	}

	@Test
	public void whatIsLeftInTheShopGoesByWhatWasCounted()
	{
		final Step betty = new Gson().fromJson("{'text':'buy 2x Eye of Newt & 200 mind runes','items':["
			+ "{'name':'Eye of Newt','ids':[221],'count':2},{'name':'mind runes','ids':[558],'count':200}]}", Step.class);
		assertEquals(200, ShopOverlay.left(betty, Collections.emptyMap(), Collections.emptyMap(), 558));
		assertEquals(2, ShopOverlay.left(betty, Map.of(558, 120), Collections.emptyMap(), 221));
		assertEquals(80, ShopOverlay.left(betty, Map.of(558, 120), Collections.emptyMap(), 558));
		assertEquals(0, ShopOverlay.left(betty, Collections.emptyMap(), Collections.emptyMap(), 12736));
	}

	@Test
	public void theAmountIsOfferedOnlyWhenTheBankAsksForOne()
	{
		assertTrue(AmountBox.isAsking("Withdraw-X"));
		assertFalse(AmountBox.isAsking("Withdraw-454"));
		assertFalse(AmountBox.isAsking("Deposit-X"));
		assertTrue(AmountBox.isAmount("Enter amount:"));
		assertFalse(AmountBox.isAmount("Show items whose names contain the following text:"));
	}

	@Test
	public void quickClicksAreCountedBeforeTheBagFills()
	{
		final BankHelper.JustTook clicks = new BankHelper.JustTook();
		clicks.took(558, 50, -200, 10);
		assertEquals(150, -clicks.counted(558, -200, 10));
		clicks.took(558, 50, -150, 10);
		assertEquals(100, -clicks.counted(558, -200, 11));
		assertEquals("they arrived", 100, -clicks.counted(558, -100, 12));
		assertEquals("the shop had none left", 200, -clicks.counted(558, -200, 20));
	}
}
