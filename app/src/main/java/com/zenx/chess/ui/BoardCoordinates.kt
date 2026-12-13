package com.zenx.chess.ui

// Board storage starts at a1. Canvas coordinates start at the top left.
fun boardColumn(square: Int, flipped: Boolean) = if (flipped) 7-square%8 else square%8
fun boardRow(square: Int, flipped: Boolean) = if (flipped) square/8 else 7-square/8
