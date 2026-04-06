package com.example.p1

sealed class BoundaryState {
    data class Ask(val kcId: Int) : BoundaryState()
    data class Terminal(
        val solvable: Set<Int>,
        val unsolvable: Set<Int>,
        val boundary: Set<Int>
    ) : BoundaryState()
}

object BoundaryDetector {

    /**
     * Get the next state for Addition (Graph v2)
     */
    fun getAdditionState(response: String): BoundaryState {
        return when (response) {
            ""      -> BoundaryState.Ask(5)  // 2A1C
            "1"     -> BoundaryState.Ask(7)  // 3A
            "11"    -> BoundaryState.Ask(6)  // 2A2C
            "111"   -> BoundaryState.Ask(8)  // 3AC
            "1111"  -> BoundaryState.Ask(9)  // 3AC2
            "11111" -> BoundaryState.Terminal(
                solvable   = setOf(1, 3, 4, 2, 5, 6, 7, 8, 9),
                unsolvable = emptySet(),
                boundary   = setOf(9)
            )
            "11110" -> BoundaryState.Terminal(
                solvable   = setOf(1, 3, 4, 5, 2, 6, 7, 8),
                unsolvable = setOf(9),
                boundary   = setOf(8)
            )
            "1110"  -> BoundaryState.Terminal(
                solvable   = setOf(1, 3, 4, 5, 2, 6, 7),
                unsolvable = setOf(8, 9),
                boundary   = setOf(5, 7)
            )
            "110"   -> BoundaryState.Ask(8)  // 3AC
            "1101"  -> BoundaryState.Ask(9)  // 3AC2
            "11011" -> BoundaryState.Terminal(
                solvable   = setOf(1, 3, 4, 5, 2, 7, 8, 9),
                unsolvable = setOf(6),
                boundary   = setOf(5)
            )
            "11010" -> BoundaryState.Terminal(
                solvable   = setOf(1, 3, 4, 5, 2, 7, 8),
                unsolvable = setOf(6, 9),
                boundary   = setOf(5, 8)
            )
            "1100"  -> BoundaryState.Terminal(
                solvable   = setOf(1, 3, 4, 5, 2, 7),
                unsolvable = setOf(6, 8, 9),
                boundary   = setOf(5, 7)
            )
            "10"    -> BoundaryState.Ask(2)  // 2A2
            "101"   -> BoundaryState.Ask(6)  // 2A2C
            "1011"  -> BoundaryState.Terminal(
                solvable   = setOf(1, 3, 4, 5, 2, 6),
                unsolvable = setOf(7, 8, 9),
                boundary   = setOf(5, 2)
            )
            "1010"  -> BoundaryState.Terminal(
                solvable   = setOf(1, 3, 4, 5, 2),
                unsolvable = setOf(6, 7, 8, 9),
                boundary   = setOf(5, 2)
            )
            "100"   -> BoundaryState.Ask(6)  // 2A2C
            "1001"  -> BoundaryState.Terminal(
                solvable   = setOf(1, 3, 4, 5, 6),
                unsolvable = setOf(2, 7, 8, 9),
                boundary   = setOf(4, 5)
            )
            "1000"  -> BoundaryState.Terminal(
                solvable   = setOf(1, 3, 4, 5),
                unsolvable = setOf(2, 6, 7, 8, 9),
                boundary   = setOf(4, 5)
            )
            "0"     -> BoundaryState.Ask(4)  // 2A1
            "01"    -> BoundaryState.Ask(3)  // 1AC
            "011"   -> BoundaryState.Ask(2)  // 2A2
            "0111"  -> BoundaryState.Ask(7)  // 3A
            "01111" -> BoundaryState.Terminal(
                solvable   = setOf(1, 3, 4, 2, 7),
                unsolvable = setOf(5, 6, 8, 9),
                boundary   = setOf(3, 4, 7)
            )
            "01110" -> BoundaryState.Terminal(
                solvable   = setOf(1, 3, 4, 2),
                unsolvable = setOf(5, 6, 7, 8, 9),
                boundary   = setOf(3, 4, 2)
            )
            "0110"  -> BoundaryState.Terminal(
                solvable   = setOf(1, 3, 4),
                unsolvable = setOf(5, 2, 6, 7, 8, 9),
                boundary   = setOf(3, 4)
            )
            "010"   -> BoundaryState.Ask(2)  // 2A2
            "0101"  -> BoundaryState.Ask(7)  // 3A
            "01011" -> BoundaryState.Terminal(
                solvable   = setOf(1, 4, 2, 7),
                unsolvable = setOf(3, 5, 6, 8, 9),
                boundary   = setOf(1, 4, 7)
            )
            "01010" -> BoundaryState.Terminal(
                solvable   = setOf(1, 4, 2),
                unsolvable = setOf(3, 5, 6, 7, 8, 9),
                boundary   = setOf(1, 4, 2)
            )
            "0100"  -> BoundaryState.Terminal(
                solvable   = setOf(1, 4),
                unsolvable = setOf(3, 5, 2, 6, 7, 8, 9),
                boundary   = setOf(1, 4)
            )
            "00"    -> BoundaryState.Ask(1)  // 1A
            "001"   -> BoundaryState.Ask(3)  // 1AC
            "0011"  -> BoundaryState.Terminal(
                solvable   = setOf(1, 3),
                unsolvable = setOf(4, 5, 2, 6, 7, 8, 9),
                boundary   = setOf(1, 3)
            )
            "0010"  -> BoundaryState.Terminal(
                solvable   = setOf(1),
                unsolvable = setOf(3, 4, 5, 2, 6, 7, 8, 9),
                boundary   = setOf(1)
            )
            "000"   -> BoundaryState.Terminal(
                solvable   = emptySet(),
                unsolvable = setOf(1, 3, 4, 5, 2, 6, 7, 8, 9),
                boundary   = setOf(1)
            )
            else -> throw IllegalArgumentException("Unknown response string: $response")
        }
    }

    /**
     * Get the next state for Subtraction (Graph v3)
     */
    fun getSubtractionState(response: String): BoundaryState {
        return when (response) {
            ""      -> BoundaryState.Ask(13) // 2S1B
            "1"     -> BoundaryState.Ask(16) // 3S
            "11"    -> BoundaryState.Ask(17) // 3SB
            "111"   -> BoundaryState.Ask(18) // 3SB2
            "1111"  -> BoundaryState.Terminal(
                solvable   = setOf(11, 12, 13, 14, 15, 16, 17, 18),
                unsolvable = emptySet(),
                boundary   = setOf(18)
            )
            "1110"  -> BoundaryState.Terminal(
                solvable   = setOf(11, 12, 13, 14, 15, 16, 17),
                unsolvable = setOf(18),
                boundary   = setOf(17)
            )
            "110"   -> BoundaryState.Ask(15) // 2S2B
            "1101"  -> BoundaryState.Terminal(
                solvable   = setOf(11, 12, 13, 14, 15, 16),
                unsolvable = setOf(17, 18),
                boundary   = setOf(15, 16)
            )
            "1100"  -> BoundaryState.Terminal(
                solvable   = setOf(11, 12, 13, 14, 16),
                unsolvable = setOf(15, 17, 18),
                boundary   = setOf(13, 16)
            )
            "10"    -> BoundaryState.Ask(14) // 2S2
            "101"   -> BoundaryState.Ask(15) // 2S2B
            "1011"  -> BoundaryState.Terminal(
                solvable   = setOf(11, 12, 13, 14, 15),
                unsolvable = setOf(16, 17, 18),
                boundary   = setOf(14, 15)
            )
            "1010"  -> BoundaryState.Terminal(
                solvable   = setOf(11, 12, 13, 14),
                unsolvable = setOf(15, 16, 17, 18),
                boundary   = setOf(13, 14)
            )
            "100"   -> BoundaryState.Ask(15) // 2S2B
            "1001"  -> BoundaryState.Terminal(
                solvable   = setOf(11, 12, 13, 15),
                unsolvable = setOf(14, 16, 17, 18),
                boundary   = setOf(12, 15)
            )
            "1000"  -> BoundaryState.Terminal(
                solvable   = setOf(11, 12, 13),
                unsolvable = setOf(14, 15, 16, 17, 18),
                boundary   = setOf(12, 13)
            )
            "0"     -> BoundaryState.Ask(12) // 2S1
            "01"    -> BoundaryState.Ask(14) // 2S2
            "011"   -> BoundaryState.Ask(16) // 3S
            "0111"  -> BoundaryState.Terminal(
                solvable   = setOf(11, 12, 14, 16),
                unsolvable = setOf(13, 15, 17, 18),
                boundary   = setOf(12, 16)
            )
            "0110"  -> BoundaryState.Terminal(
                solvable   = setOf(11, 12, 14),
                unsolvable = setOf(13, 15, 16, 17, 18),
                boundary   = setOf(12, 14)
            )
            "010"   -> BoundaryState.Terminal(
                solvable   = setOf(11, 12),
                unsolvable = setOf(13, 14, 15, 16, 17, 18),
                boundary   = setOf(12)
            )
            "00"    -> BoundaryState.Ask(11) // 1S
            "001"   -> BoundaryState.Terminal(
                solvable   = setOf(11),
                unsolvable = setOf(12, 13, 14, 15, 16, 17, 18),
                boundary   = setOf(11)
            )
            "000"   -> BoundaryState.Terminal(
                solvable   = emptySet(),
                unsolvable = setOf(11, 12, 13, 14, 15, 16, 17, 18),
                boundary   = setOf(11)
            )
            else -> throw IllegalArgumentException("Unknown response string: $response")
        }
    }
}
