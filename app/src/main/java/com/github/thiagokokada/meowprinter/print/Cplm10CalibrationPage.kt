package com.github.thiagokokada.meowprinter.print

object Cplm10CalibrationPage {
    fun createRows(): List<BooleanArray> {
        val width = CatPrinterProtocol.PRINT_WIDTH
        val height = 72

        return List(height) { y ->
            BooleanArray(width) { x ->
                when {
                    x >= 96 -> false
                    y in 4..9 && x in 4..90 -> true
                    y in 15..59 && x in 4..9 -> true
                    y in 15..59 && x in 85..90 -> true
                    y in 65..70 && x in 4..90 -> true
                    y in 23..50 && x in 22..34 -> true
                    y in 23..50 && x in 49..61 ->
                        (y / 4) % 2 == 0
                    else -> false
                }
            }
        }
    }
}
