package com.vvvlg.fairtrade.version;

import com.mojang.datafixers.util.Function10;
import com.mojang.datafixers.util.Function11;
import com.mojang.datafixers.util.Function12;
import com.mojang.datafixers.util.Function7;
import com.mojang.datafixers.util.Function8;
import com.mojang.datafixers.util.Function9;
import java.util.function.Function;
import net.minecraft.network.codec.StreamCodec;

/**
 * StreamCodec.composite for more fields than 1.21.1's six: the 26.x payloads have up to eleven. The build for 1.21.1
 * sends every `StreamCodec.composite(` here (see versions/1.21.1/port.java.replace), so one spelling covers both.
 */
public final class Composite {
	private Composite() {
	}

	public static <B, C, T1> StreamCodec<B, C> composite(
		StreamCodec<? super B, T1> c1, Function<C, T1> g1,
		Function<T1, C> factory) {
		return StreamCodec.composite(c1, g1, factory);
	}

	public static <B, C, T1, T2> StreamCodec<B, C> composite(
		StreamCodec<? super B, T1> c1, Function<C, T1> g1,
		StreamCodec<? super B, T2> c2, Function<C, T2> g2,
		java.util.function.BiFunction<T1, T2, C> factory) {
		return StreamCodec.composite(c1, g1, c2, g2, factory);
	}

	public static <B, C, T1, T2, T3> StreamCodec<B, C> composite(
		StreamCodec<? super B, T1> c1, Function<C, T1> g1,
		StreamCodec<? super B, T2> c2, Function<C, T2> g2,
		StreamCodec<? super B, T3> c3, Function<C, T3> g3,
		com.mojang.datafixers.util.Function3<T1, T2, T3, C> factory) {
		return StreamCodec.composite(c1, g1, c2, g2, c3, g3, factory);
	}

	public static <B, C, T1, T2, T3, T4> StreamCodec<B, C> composite(
		StreamCodec<? super B, T1> c1, Function<C, T1> g1,
		StreamCodec<? super B, T2> c2, Function<C, T2> g2,
		StreamCodec<? super B, T3> c3, Function<C, T3> g3,
		StreamCodec<? super B, T4> c4, Function<C, T4> g4,
		com.mojang.datafixers.util.Function4<T1, T2, T3, T4, C> factory) {
		return StreamCodec.composite(c1, g1, c2, g2, c3, g3, c4, g4, factory);
	}

	public static <B, C, T1, T2, T3, T4, T5> StreamCodec<B, C> composite(
		StreamCodec<? super B, T1> c1, Function<C, T1> g1,
		StreamCodec<? super B, T2> c2, Function<C, T2> g2,
		StreamCodec<? super B, T3> c3, Function<C, T3> g3,
		StreamCodec<? super B, T4> c4, Function<C, T4> g4,
		StreamCodec<? super B, T5> c5, Function<C, T5> g5,
		com.mojang.datafixers.util.Function5<T1, T2, T3, T4, T5, C> factory) {
		return StreamCodec.composite(c1, g1, c2, g2, c3, g3, c4, g4, c5, g5, factory);
	}

	public static <B, C, T1, T2, T3, T4, T5, T6> StreamCodec<B, C> composite(
		StreamCodec<? super B, T1> c1, Function<C, T1> g1,
		StreamCodec<? super B, T2> c2, Function<C, T2> g2,
		StreamCodec<? super B, T3> c3, Function<C, T3> g3,
		StreamCodec<? super B, T4> c4, Function<C, T4> g4,
		StreamCodec<? super B, T5> c5, Function<C, T5> g5,
		StreamCodec<? super B, T6> c6, Function<C, T6> g6,
		com.mojang.datafixers.util.Function6<T1, T2, T3, T4, T5, T6, C> factory) {
		return StreamCodec.composite(c1, g1, c2, g2, c3, g3, c4, g4, c5, g5, c6, g6, factory);
	}

	public static <B, C, T1, T2, T3, T4, T5, T6, T7> StreamCodec<B, C> composite(
		StreamCodec<? super B, T1> c1, Function<C, T1> g1,
		StreamCodec<? super B, T2> c2, Function<C, T2> g2,
		StreamCodec<? super B, T3> c3, Function<C, T3> g3,
		StreamCodec<? super B, T4> c4, Function<C, T4> g4,
		StreamCodec<? super B, T5> c5, Function<C, T5> g5,
		StreamCodec<? super B, T6> c6, Function<C, T6> g6,
		StreamCodec<? super B, T7> c7, Function<C, T7> g7,
		Function7<T1, T2, T3, T4, T5, T6, T7, C> factory) {
		return new StreamCodec<>() {
			@Override
			public C decode(B buffer) {
				T1 v1 = c1.decode(buffer);
				T2 v2 = c2.decode(buffer);
				T3 v3 = c3.decode(buffer);
				T4 v4 = c4.decode(buffer);
				T5 v5 = c5.decode(buffer);
				T6 v6 = c6.decode(buffer);
				T7 v7 = c7.decode(buffer);
				return factory.apply(v1, v2, v3, v4, v5, v6, v7);
			}

			@Override
			public void encode(B buffer, C value) {
				c1.encode(buffer, g1.apply(value));
				c2.encode(buffer, g2.apply(value));
				c3.encode(buffer, g3.apply(value));
				c4.encode(buffer, g4.apply(value));
				c5.encode(buffer, g5.apply(value));
				c6.encode(buffer, g6.apply(value));
				c7.encode(buffer, g7.apply(value));
			}
		};
	}

	public static <B, C, T1, T2, T3, T4, T5, T6, T7, T8> StreamCodec<B, C> composite(
		StreamCodec<? super B, T1> c1, Function<C, T1> g1,
		StreamCodec<? super B, T2> c2, Function<C, T2> g2,
		StreamCodec<? super B, T3> c3, Function<C, T3> g3,
		StreamCodec<? super B, T4> c4, Function<C, T4> g4,
		StreamCodec<? super B, T5> c5, Function<C, T5> g5,
		StreamCodec<? super B, T6> c6, Function<C, T6> g6,
		StreamCodec<? super B, T7> c7, Function<C, T7> g7,
		StreamCodec<? super B, T8> c8, Function<C, T8> g8,
		Function8<T1, T2, T3, T4, T5, T6, T7, T8, C> factory) {
		return new StreamCodec<>() {
			@Override
			public C decode(B buffer) {
				T1 v1 = c1.decode(buffer);
				T2 v2 = c2.decode(buffer);
				T3 v3 = c3.decode(buffer);
				T4 v4 = c4.decode(buffer);
				T5 v5 = c5.decode(buffer);
				T6 v6 = c6.decode(buffer);
				T7 v7 = c7.decode(buffer);
				T8 v8 = c8.decode(buffer);
				return factory.apply(v1, v2, v3, v4, v5, v6, v7, v8);
			}

			@Override
			public void encode(B buffer, C value) {
				c1.encode(buffer, g1.apply(value));
				c2.encode(buffer, g2.apply(value));
				c3.encode(buffer, g3.apply(value));
				c4.encode(buffer, g4.apply(value));
				c5.encode(buffer, g5.apply(value));
				c6.encode(buffer, g6.apply(value));
				c7.encode(buffer, g7.apply(value));
				c8.encode(buffer, g8.apply(value));
			}
		};
	}

	public static <B, C, T1, T2, T3, T4, T5, T6, T7, T8, T9> StreamCodec<B, C> composite(
		StreamCodec<? super B, T1> c1, Function<C, T1> g1,
		StreamCodec<? super B, T2> c2, Function<C, T2> g2,
		StreamCodec<? super B, T3> c3, Function<C, T3> g3,
		StreamCodec<? super B, T4> c4, Function<C, T4> g4,
		StreamCodec<? super B, T5> c5, Function<C, T5> g5,
		StreamCodec<? super B, T6> c6, Function<C, T6> g6,
		StreamCodec<? super B, T7> c7, Function<C, T7> g7,
		StreamCodec<? super B, T8> c8, Function<C, T8> g8,
		StreamCodec<? super B, T9> c9, Function<C, T9> g9,
		Function9<T1, T2, T3, T4, T5, T6, T7, T8, T9, C> factory) {
		return new StreamCodec<>() {
			@Override
			public C decode(B buffer) {
				T1 v1 = c1.decode(buffer);
				T2 v2 = c2.decode(buffer);
				T3 v3 = c3.decode(buffer);
				T4 v4 = c4.decode(buffer);
				T5 v5 = c5.decode(buffer);
				T6 v6 = c6.decode(buffer);
				T7 v7 = c7.decode(buffer);
				T8 v8 = c8.decode(buffer);
				T9 v9 = c9.decode(buffer);
				return factory.apply(v1, v2, v3, v4, v5, v6, v7, v8, v9);
			}

			@Override
			public void encode(B buffer, C value) {
				c1.encode(buffer, g1.apply(value));
				c2.encode(buffer, g2.apply(value));
				c3.encode(buffer, g3.apply(value));
				c4.encode(buffer, g4.apply(value));
				c5.encode(buffer, g5.apply(value));
				c6.encode(buffer, g6.apply(value));
				c7.encode(buffer, g7.apply(value));
				c8.encode(buffer, g8.apply(value));
				c9.encode(buffer, g9.apply(value));
			}
		};
	}

	public static <B, C, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10> StreamCodec<B, C> composite(
		StreamCodec<? super B, T1> c1, Function<C, T1> g1,
		StreamCodec<? super B, T2> c2, Function<C, T2> g2,
		StreamCodec<? super B, T3> c3, Function<C, T3> g3,
		StreamCodec<? super B, T4> c4, Function<C, T4> g4,
		StreamCodec<? super B, T5> c5, Function<C, T5> g5,
		StreamCodec<? super B, T6> c6, Function<C, T6> g6,
		StreamCodec<? super B, T7> c7, Function<C, T7> g7,
		StreamCodec<? super B, T8> c8, Function<C, T8> g8,
		StreamCodec<? super B, T9> c9, Function<C, T9> g9,
		StreamCodec<? super B, T10> c10, Function<C, T10> g10,
		Function10<T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, C> factory) {
		return new StreamCodec<>() {
			@Override
			public C decode(B buffer) {
				T1 v1 = c1.decode(buffer);
				T2 v2 = c2.decode(buffer);
				T3 v3 = c3.decode(buffer);
				T4 v4 = c4.decode(buffer);
				T5 v5 = c5.decode(buffer);
				T6 v6 = c6.decode(buffer);
				T7 v7 = c7.decode(buffer);
				T8 v8 = c8.decode(buffer);
				T9 v9 = c9.decode(buffer);
				T10 v10 = c10.decode(buffer);
				return factory.apply(v1, v2, v3, v4, v5, v6, v7, v8, v9, v10);
			}

			@Override
			public void encode(B buffer, C value) {
				c1.encode(buffer, g1.apply(value));
				c2.encode(buffer, g2.apply(value));
				c3.encode(buffer, g3.apply(value));
				c4.encode(buffer, g4.apply(value));
				c5.encode(buffer, g5.apply(value));
				c6.encode(buffer, g6.apply(value));
				c7.encode(buffer, g7.apply(value));
				c8.encode(buffer, g8.apply(value));
				c9.encode(buffer, g9.apply(value));
				c10.encode(buffer, g10.apply(value));
			}
		};
	}

	public static <B, C, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11> StreamCodec<B, C> composite(
		StreamCodec<? super B, T1> c1, Function<C, T1> g1,
		StreamCodec<? super B, T2> c2, Function<C, T2> g2,
		StreamCodec<? super B, T3> c3, Function<C, T3> g3,
		StreamCodec<? super B, T4> c4, Function<C, T4> g4,
		StreamCodec<? super B, T5> c5, Function<C, T5> g5,
		StreamCodec<? super B, T6> c6, Function<C, T6> g6,
		StreamCodec<? super B, T7> c7, Function<C, T7> g7,
		StreamCodec<? super B, T8> c8, Function<C, T8> g8,
		StreamCodec<? super B, T9> c9, Function<C, T9> g9,
		StreamCodec<? super B, T10> c10, Function<C, T10> g10,
		StreamCodec<? super B, T11> c11, Function<C, T11> g11,
		Function11<T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, C> factory) {
		return new StreamCodec<>() {
			@Override
			public C decode(B buffer) {
				T1 v1 = c1.decode(buffer);
				T2 v2 = c2.decode(buffer);
				T3 v3 = c3.decode(buffer);
				T4 v4 = c4.decode(buffer);
				T5 v5 = c5.decode(buffer);
				T6 v6 = c6.decode(buffer);
				T7 v7 = c7.decode(buffer);
				T8 v8 = c8.decode(buffer);
				T9 v9 = c9.decode(buffer);
				T10 v10 = c10.decode(buffer);
				T11 v11 = c11.decode(buffer);
				return factory.apply(v1, v2, v3, v4, v5, v6, v7, v8, v9, v10, v11);
			}

			@Override
			public void encode(B buffer, C value) {
				c1.encode(buffer, g1.apply(value));
				c2.encode(buffer, g2.apply(value));
				c3.encode(buffer, g3.apply(value));
				c4.encode(buffer, g4.apply(value));
				c5.encode(buffer, g5.apply(value));
				c6.encode(buffer, g6.apply(value));
				c7.encode(buffer, g7.apply(value));
				c8.encode(buffer, g8.apply(value));
				c9.encode(buffer, g9.apply(value));
				c10.encode(buffer, g10.apply(value));
				c11.encode(buffer, g11.apply(value));
			}
		};
	}

	public static <B, C, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12> StreamCodec<B, C> composite(
		StreamCodec<? super B, T1> c1, Function<C, T1> g1,
		StreamCodec<? super B, T2> c2, Function<C, T2> g2,
		StreamCodec<? super B, T3> c3, Function<C, T3> g3,
		StreamCodec<? super B, T4> c4, Function<C, T4> g4,
		StreamCodec<? super B, T5> c5, Function<C, T5> g5,
		StreamCodec<? super B, T6> c6, Function<C, T6> g6,
		StreamCodec<? super B, T7> c7, Function<C, T7> g7,
		StreamCodec<? super B, T8> c8, Function<C, T8> g8,
		StreamCodec<? super B, T9> c9, Function<C, T9> g9,
		StreamCodec<? super B, T10> c10, Function<C, T10> g10,
		StreamCodec<? super B, T11> c11, Function<C, T11> g11,
		StreamCodec<? super B, T12> c12, Function<C, T12> g12,
		Function12<T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, C> factory) {
		return new StreamCodec<>() {
			@Override
			public C decode(B buffer) {
				T1 v1 = c1.decode(buffer);
				T2 v2 = c2.decode(buffer);
				T3 v3 = c3.decode(buffer);
				T4 v4 = c4.decode(buffer);
				T5 v5 = c5.decode(buffer);
				T6 v6 = c6.decode(buffer);
				T7 v7 = c7.decode(buffer);
				T8 v8 = c8.decode(buffer);
				T9 v9 = c9.decode(buffer);
				T10 v10 = c10.decode(buffer);
				T11 v11 = c11.decode(buffer);
				T12 v12 = c12.decode(buffer);
				return factory.apply(v1, v2, v3, v4, v5, v6, v7, v8, v9, v10, v11, v12);
			}

			@Override
			public void encode(B buffer, C value) {
				c1.encode(buffer, g1.apply(value));
				c2.encode(buffer, g2.apply(value));
				c3.encode(buffer, g3.apply(value));
				c4.encode(buffer, g4.apply(value));
				c5.encode(buffer, g5.apply(value));
				c6.encode(buffer, g6.apply(value));
				c7.encode(buffer, g7.apply(value));
				c8.encode(buffer, g8.apply(value));
				c9.encode(buffer, g9.apply(value));
				c10.encode(buffer, g10.apply(value));
				c11.encode(buffer, g11.apply(value));
				c12.encode(buffer, g12.apply(value));
			}
		};
	}

}
