// Copyright (c) 2026, Previn. BSD 2-Clause, see LICENSE.
package com.b0atyguide.data;

import java.util.Arrays;
import java.util.List;
import java.util.function.IntUnaryOperator;
import java.util.function.ToIntFunction;

/** A signal the game itself sets when a step is done. */
public class Completion
{
	public static final String KIND_DIARY = "diary";
	public static final String KIND_SKILL = "skill";

	private String kind;
	private int varplayer;
	private List<VarbitState> varbits;
	private String varplayerName;
	private int bit;
	private String skill;
	private int level;

	public String getKind()
	{
		return kind;
	}

	/** Whether this waits on that kind of thing, on its own or among others. */
	public boolean hasKind(String wanted)
	{
		return kind != null && Arrays.asList(kind.split("\\+")).contains(wanted);
	}

	/**
	 * The VarPlayer id itself, not its name. Plugin Hub forbids reflection, so
	 * the number has to arrive in the data rather than be looked up at runtime.
	 */
	public int getVarplayer()
	{
		return varplayer;
	}

	/** The RuneLite constant name, for logs and for diffing the data. */
	public String getVarplayerName()
	{
		return varplayerName;
	}

	public int getBit()
	{
		return bit;
	}

	public boolean isDiary()
	{
		return KIND_DIARY.equals(kind) && (hasDiaryCondition() || hasVarbitCondition());
	}

	/** The {@code net.runelite.api.Skill} name, or null when this is not a skill. */
	public String getSkill()
	{
		return skill;
	}

	/** The level that finishes the step. */
	public int getLevel()
	{
		return level;
	}

	public boolean isSkill()
	{
		return KIND_SKILL.equals(kind) && skill != null && level >= 1 && level <= 99;
	}

	/** Whether this bit is set in the value the client reports. */
	public boolean isSetIn(int varplayerValue)
	{
		return ((varplayerValue >> bit) & 1) == 1;
	}

	/** Whether every condition this step records is now true. */
	public boolean isSatisfiedBy(IntUnaryOperator varplayer, ToIntFunction<String> level)
	{
		return isSatisfiedBy(varplayer, id -> 0, level);
	}

	/** Whole diary tiers: a reward claimed, or a tier's tasks finished. */
	public boolean hasVarbitCondition()
	{
		return varbits != null && !varbits.isEmpty();
	}

	/** @param varbit reads a varbit by id; like a VarPlayer, a plain read */
	public boolean isSatisfiedBy(IntUnaryOperator varplayer, IntUnaryOperator varbit,
		ToIntFunction<String> level)
	{
		boolean any = false;
		if (hasVarbitCondition())
		{
			any = true;
			for (VarbitState state : varbits)
			{
				if (varbit.applyAsInt(state.varbit) != state.value)
				{
					return false;
				}
			}
		}

		if (hasDiaryCondition())
		{
			any = true;
			if (!isSetIn(varplayer.applyAsInt(this.varplayer)))
			{
				return false;
			}
		}

		if (hasSkillCondition())
		{
			any = true;
			if (level.applyAsInt(skill) < this.level)
			{
				return false;
			}
		}

		return any;
	}

	/** At least one condition, and no varbit entry that would read as zero. */
	public boolean isValid()
	{
		if (varbits != null)
		{
			for (VarbitState state : varbits)
			{
				if (state == null || state.varbit <= 0 || state.value <= 0)
				{
					return false;
				}
			}
		}
		return hasDiaryCondition() || hasVarbitCondition() || hasSkillCondition();
	}

	/** One varbit and the exact value that means done. */
	public static final class VarbitState
	{
		private int varbit;
		private String varbitName;
		private int value;

		public int getVarbit()
		{
			return varbit;
		}

		/** The RuneLite constant name, for logs and for diffing the data. */
		public String getVarbitName()
		{
			return varbitName;
		}

		public int getValue()
		{
			return value;
		}
	}

	/** A diary task bit worth reading. */
	public boolean hasDiaryCondition()
	{
		return varplayer > 0 && bit >= 0 && bit <= 31;
	}

	/** A real skill level worth reading. */
	public boolean hasSkillCondition()
	{
		return skill != null && level >= 1 && level <= 99;
	}
}
