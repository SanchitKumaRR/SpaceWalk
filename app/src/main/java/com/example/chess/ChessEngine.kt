package com.example.chess

import kotlin.math.abs

data class ChessMove(
    val fromRow: Int,
    val fromCol: Int,
    val toRow: Int,
    val toCol: Int,
    val promotion: Char? = null,
) {
    fun toUci(): String {
        val fFile = ('a' + fromCol)
        val fRank = (8 - fromRow)
        val tFile = ('a' + toCol)
        val tRank = (8 - toRow)
        val promo = promotion?.lowercaseChar()?.toString().orEmpty()
        return "$fFile$fRank$tFile$tRank$promo"
    }

    companion object {
        fun fromUci(uci: String): ChessMove? {
            val s = uci.trim().lowercase()
            if (s.length < 4) return null
            val fc = s[0] - 'a'
            val fr = 8 - (s[1] - '0')
            val tc = s[2] - 'a'
            val tr = 8 - (s[3] - '0')
            if (fc !in 0..7 || fr !in 0..7 || tc !in 0..7 || tr !in 0..7) return null
            val promo = s.getOrNull(4)?.takeIf { it in setOf('q', 'r', 'b', 'n') }
            return ChessMove(fr, fc, tr, tc, promo)
        }
    }
}

data class ChessEvalResult(
    val bestMove: ChessMove?,
    val scoreCp: Int,
    val depthSearched: Int,
    val nodesEvaluated: Int,
    val legalMoveCount: Int,
    val status: String, // "ok", "check", "checkmate", "stalemate"
    val pvLine: List<String>,
)

data class ChessBoardRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val whiteAtBottom: Boolean = true,
) {
    fun squareCenter(square: String): Pair<Float, Float>? {
        val s = square.trim().lowercase()
        if (s.length < 2) return null
        val file = s[0] - 'a'
        val rank = s[1] - '0'
        if (file !in 0..7 || rank !in 1..8) return null
        val cellW = (right - left) / 8f
        val cellH = (bottom - top) / 8f
        val col = if (whiteAtBottom) file else 7 - file
        val row = if (whiteAtBottom) 8 - rank else rank - 1
        return (left + (col + 0.5f) * cellW) to (top + (row + 0.5f) * cellH)
    }

    fun pixelToSquare(x: Float, y: Float): String? {
        if (x < left || x > right || y < top || y > bottom) return null
        val cellW = (right - left) / 8f
        val cellH = (bottom - top) / 8f
        val col = ((x - left) / cellW).toInt().coerceIn(0, 7)
        val row = ((y - top) / cellH).toInt().coerceIn(0, 7)
        val file = if (whiteAtBottom) col else 7 - col
        val rank = if (whiteAtBottom) 8 - row else row + 1
        return "${'a' + file}$rank"
    }
}

/**
 * Pure-Kotlin Chess Engine with full legal move generation, castling, en passant, promotion,
 * check/checkmate/stalemate detection, Alpha-Beta Minimax search, MVV-LVA move ordering,
 * Piece-Square Tables (PST), FEN parsing/export, and pixel-to-square board calibration.
 */
class ChessPosition(
    val board: Array<CharArray>, // 8x8, row 0 = rank 8, uppercase = White, lowercase = Black, '.' = empty
    var whiteToMove: Boolean = true,
    var castleWK: Boolean = true,
    var castleWQ: Boolean = true,
    var castleBK: Boolean = true,
    var castleBQ: Boolean = true,
    var enPassantRow: Int = -1,
    var enPassantCol: Int = -1,
    var halfMoveClock: Int = 0,
    var fullMoveNumber: Int = 1,
) {
    fun copy(): ChessPosition = ChessPosition(
        board = Array(8) { r -> board[r].copyOf() },
        whiteToMove = whiteToMove,
        castleWK = castleWK,
        castleWQ = castleWQ,
        castleBK = castleBK,
        castleBQ = castleBQ,
        enPassantRow = enPassantRow,
        enPassantCol = enPassantCol,
        halfMoveClock = halfMoveClock,
        fullMoveNumber = fullMoveNumber,
    )

    fun toFen(): String {
        val rows = (0..7).joinToString("/") { r ->
            buildString {
                var empty = 0
                for (c in 0..7) {
                    val p = board[r][c]
                    if (p == '.') {
                        empty++
                    } else {
                        if (empty > 0) {
                            append(empty)
                            empty = 0
                        }
                        append(p)
                    }
                }
                if (empty > 0) append(empty)
            }
        }
        val turn = if (whiteToMove) "w" else "b"
        val castle = buildString {
            if (castleWK) append('K')
            if (castleWQ) append('Q')
            if (castleBK) append('k')
            if (castleBQ) append('q')
        }.ifEmpty { "-" }
        val ep = if (enPassantRow in 0..7 && enPassantCol in 0..7) {
            "${'a' + enPassantCol}${8 - enPassantRow}"
        } else "-"
        return "$rows $turn $castle $ep $halfMoveClock $fullMoveNumber"
    }

    fun toAsciiBoard(): String = buildString {
        appendLine("  +-----------------+")
        for (r in 0..7) {
            append("${8 - r} | ")
            for (c in 0..7) {
                append(board[r][c]).append(' ')
            }
            appendLine("|")
        }
        appendLine("  +-----------------+")
        appendLine("    a b c d e f g h")
    }.trimEnd()

    fun isWhitePiece(c: Char): Boolean = c in 'A'..'Z'
    fun isBlackPiece(c: Char): Boolean = c in 'a'..'z'
    fun isSidePiece(c: Char, white: Boolean): Boolean = if (white) isWhitePiece(c) else isBlackPiece(c)

    fun findKing(white: Boolean): Pair<Int, Int>? {
        val target = if (white) 'K' else 'k'
        for (r in 0..7) for (c in 0..7) if (board[r][c] == target) return r to c
        return null
    }

    fun isSquareAttacked(row: Int, col: Int, byWhite: Boolean): Boolean {
        // Pawn attacks
        val pawnRow = if (byWhite) row + 1 else row - 1
        val pawnChar = if (byWhite) 'P' else 'p'
        if (pawnRow in 0..7) {
            if (col - 1 >= 0 && board[pawnRow][col - 1] == pawnChar) return true
            if (col + 1 <= 7 && board[pawnRow][col + 1] == pawnChar) return true
        }
        // Knight attacks
        val knightChar = if (byWhite) 'N' else 'n'
        val kOffsets = arrayOf(-2 to -1, -2 to 1, -1 to -2, -1 to 2, 1 to -2, 1 to 2, 2 to -1, 2 to 1)
        for ((dr, dc) in kOffsets) {
            val nr = row + dr; val nc = col + dc
            if (nr in 0..7 && nc in 0..7 && board[nr][nc] == knightChar) return true
        }
        // King attacks
        val kingChar = if (byWhite) 'K' else 'k'
        for (dr in -1..1) for (dc in -1..1) {
            if (dr == 0 && dc == 0) continue
            val nr = row + dr; val nc = col + dc
            if (nr in 0..7 && nc in 0..7 && board[nr][nc] == kingChar) return true
        }
        // Orthogonal sliders (R, Q)
        val rookChar = if (byWhite) 'R' else 'r'
        val queenChar = if (byWhite) 'Q' else 'q'
        val orthoDirs = arrayOf(-1 to 0, 1 to 0, 0 to -1, 0 to 1)
        for ((dr, dc) in orthoDirs) {
            var nr = row + dr; var nc = col + dc
            while (nr in 0..7 && nc in 0..7) {
                val p = board[nr][nc]
                if (p != '.') {
                    if (p == rookChar || p == queenChar) return true
                    break
                }
                nr += dr; nc += dc
            }
        }
        // Diagonal sliders (B, Q)
        val bishopChar = if (byWhite) 'B' else 'b'
        val diagDirs = arrayOf(-1 to -1, -1 to 1, 1 to -1, 1 to 1)
        for ((dr, dc) in diagDirs) {
            var nr = row + dr; var nc = col + dc
            while (nr in 0..7 && nc in 0..7) {
                val p = board[nr][nc]
                if (p != '.') {
                    if (p == bishopChar || p == queenChar) return true
                    break
                }
                nr += dr; nc += dc
            }
        }
        return false
    }

    fun isInCheck(white: Boolean = whiteToMove): Boolean {
        val king = findKing(white) ?: return false
        return isSquareAttacked(king.first, king.second, byWhite = !white)
    }

    fun generatePseudoMoves(): List<ChessMove> {
        val moves = mutableListOf<ChessMove>()
        val w = whiteToMove
        for (r in 0..7) {
            for (c in 0..7) {
                val p = board[r][c]
                if (!isSidePiece(p, w)) continue
                when (p.lowercaseChar()) {
                    'p' -> genPawnMoves(r, c, w, moves)
                    'n' -> {
                        val offsets = arrayOf(-2 to -1, -2 to 1, -1 to -2, -1 to 2, 1 to -2, 1 to 2, 2 to -1, 2 to 1)
                        for ((dr, dc) in offsets) {
                            val nr = r + dr; val nc = c + dc
                            if (nr in 0..7 && nc in 0..7 && !isSidePiece(board[nr][nc], w)) {
                                moves += ChessMove(r, c, nr, nc)
                            }
                        }
                    }
                    'b' -> genSliderMoves(r, c, w, arrayOf(-1 to -1, -1 to 1, 1 to -1, 1 to 1), moves)
                    'r' -> genSliderMoves(r, c, w, arrayOf(-1 to 0, 1 to 0, 0 to -1, 0 to 1), moves)
                    'q' -> genSliderMoves(
                        r, c, w,
                        arrayOf(-1 to -1, -1 to 1, 1 to -1, 1 to 1, -1 to 0, 1 to 0, 0 to -1, 0 to 1),
                        moves,
                    )
                    'k' -> {
                        for (dr in -1..1) for (dc in -1..1) {
                            if (dr == 0 && dc == 0) continue
                            val nr = r + dr; val nc = c + dc
                            if (nr in 0..7 && nc in 0..7 && !isSidePiece(board[nr][nc], w)) {
                                moves += ChessMove(r, c, nr, nc)
                            }
                        }
                        genCastling(w, moves)
                    }
                }
            }
        }
        return moves
    }

    private fun genPawnMoves(r: Int, c: Int, w: Boolean, out: MutableList<ChessMove>) {
        val dir = if (w) -1 else 1
        val startRow = if (w) 6 else 1
        val promoRow = if (w) 0 else 7
        val r1 = r + dir
        if (r1 in 0..7 && board[r1][c] == '.') {
            if (r1 == promoRow) {
                for (pr in listOf('q', 'r', 'b', 'n')) out += ChessMove(r, c, r1, c, pr)
            } else {
                out += ChessMove(r, c, r1, c)
                val r2 = r + 2 * dir
                if (r == startRow && board[r2][c] == '.') {
                    out += ChessMove(r, c, r2, c)
                }
            }
        }
        for (dc in listOf(-1, 1)) {
            val nc = c + dc
            if (r1 in 0..7 && nc in 0..7) {
                val target = board[r1][nc]
                if (target != '.' && !isSidePiece(target, w)) {
                    if (r1 == promoRow) {
                        for (pr in listOf('q', 'r', 'b', 'n')) out += ChessMove(r, c, r1, nc, pr)
                    } else {
                        out += ChessMove(r, c, r1, nc)
                    }
                } else if (r1 == enPassantRow && nc == enPassantCol) {
                    out += ChessMove(r, c, r1, nc)
                }
            }
        }
    }

    private fun genSliderMoves(r: Int, c: Int, w: Boolean, dirs: Array<Pair<Int, Int>>, out: MutableList<ChessMove>) {
        for ((dr, dc) in dirs) {
            var nr = r + dr; var nc = c + dc
            while (nr in 0..7 && nc in 0..7) {
                val p = board[nr][nc]
                if (p == '.') {
                    out += ChessMove(r, c, nr, nc)
                } else {
                    if (!isSidePiece(p, w)) out += ChessMove(r, c, nr, nc)
                    break
                }
                nr += dr; nc += dc
            }
        }
    }

    private fun genCastling(w: Boolean, out: MutableList<ChessMove>) {
        if (isInCheck(w)) return
        if (w) {
            if (castleWK && board[7][5] == '.' && board[7][6] == '.' &&
                !isSquareAttacked(7, 5, false) && !isSquareAttacked(7, 6, false)
            ) out += ChessMove(7, 4, 7, 6)
            if (castleWQ && board[7][3] == '.' && board[7][2] == '.' && board[7][1] == '.' &&
                !isSquareAttacked(7, 3, false) && !isSquareAttacked(7, 2, false)
            ) out += ChessMove(7, 4, 7, 2)
        } else {
            if (castleBK && board[0][5] == '.' && board[0][6] == '.' &&
                !isSquareAttacked(0, 5, true) && !isSquareAttacked(0, 6, true)
            ) out += ChessMove(0, 4, 0, 6)
            if (castleBQ && board[0][3] == '.' && board[0][2] == '.' && board[0][1] == '.' &&
                !isSquareAttacked(0, 3, true) && !isSquareAttacked(0, 2, true)
            ) out += ChessMove(0, 4, 0, 2)
        }
    }

    fun applyMove(m: ChessMove): ChessPosition {
        val next = copy()
        val piece = next.board[m.fromRow][m.fromCol]
        val captured = next.board[m.toRow][m.toCol]
        val isPawn = piece.lowercaseChar() == 'p'

        next.board[m.fromRow][m.fromCol] = '.'
        val placed = if (m.promotion != null) {
            if (whiteToMove) m.promotion.uppercaseChar() else m.promotion.lowercaseChar()
        } else piece
        next.board[m.toRow][m.toCol] = placed

        // En passant capture
        if (isPawn && m.toRow == enPassantRow && m.toCol == enPassantCol && captured == '.') {
            val capRow = if (whiteToMove) m.toRow + 1 else m.toRow - 1
            next.board[capRow][m.toCol] = '.'
        }

        // Castling rook move
        if (piece == 'K' && m.fromRow == 7 && m.fromCol == 4) {
            if (m.toCol == 6) { next.board[7][5] = 'R'; next.board[7][7] = '.' }
            if (m.toCol == 2) { next.board[7][3] = 'R'; next.board[7][0] = '.' }
            next.castleWK = false; next.castleWQ = false
        }
        if (piece == 'k' && m.fromRow == 0 && m.fromCol == 4) {
            if (m.toCol == 6) { next.board[0][5] = 'r'; next.board[0][7] = '.' }
            if (m.toCol == 2) { next.board[0][3] = 'r'; next.board[0][0] = '.' }
            next.castleBK = false; next.castleBQ = false
        }
        if ((m.fromRow == 7 && m.fromCol == 7) || (m.toRow == 7 && m.toCol == 7)) next.castleWK = false
        if ((m.fromRow == 7 && m.fromCol == 0) || (m.toRow == 7 && m.toCol == 0)) next.castleWQ = false
        if ((m.fromRow == 0 && m.fromCol == 7) || (m.toRow == 0 && m.toCol == 7)) next.castleBK = false
        if ((m.fromRow == 0 && m.fromCol == 0) || (m.toRow == 0 && m.toCol == 0)) next.castleBQ = false

        // Set new en passant target square
        if (isPawn && abs(m.toRow - m.fromRow) == 2) {
            next.enPassantRow = (m.fromRow + m.toRow) / 2
            next.enPassantCol = m.fromCol
        } else {
            next.enPassantRow = -1
            next.enPassantCol = -1
        }

        next.halfMoveClock = if (isPawn || captured != '.') 0 else halfMoveClock + 1
        if (!whiteToMove) next.fullMoveNumber++
        next.whiteToMove = !whiteToMove
        return next
    }

    fun generateLegalMoves(): List<ChessMove> =
        generatePseudoMoves().filter { m ->
            val after = applyMove(m)
            !after.isInCheck(whiteToMove)
        }

    companion object {
        const val START_FEN = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"

        fun fromFen(fen: String): ChessPosition? = runCatching {
            val parts = fen.trim().split(Regex("\\s+"))
            if (parts.isEmpty()) return null
            val rows = parts[0].split("/")
            if (rows.size != 8) return null
            val board = Array(8) { CharArray(8) { '.' } }
            for (r in 0..7) {
                var c = 0
                for (ch in rows[r]) {
                    if (ch.isDigit()) {
                        c += ch - '0'
                    } else if (c in 0..7) {
                        board[r][c++] = ch
                    }
                }
            }
            val whiteToMove = parts.getOrNull(1)?.lowercase() != "b"
            val castle = parts.getOrNull(2) ?: "KQkq"
            val ep = parts.getOrNull(3) ?: "-"
            val epCol = if (ep.length == 2 && ep[0] in 'a'..'h') ep[0] - 'a' else -1
            val epRow = if (ep.length == 2 && ep[1] in '1'..'8') 8 - (ep[1] - '0') else -1
            val half = parts.getOrNull(4)?.toIntOrNull() ?: 0
            val full = parts.getOrNull(5)?.toIntOrNull() ?: 1
            ChessPosition(
                board = board,
                whiteToMove = whiteToMove,
                castleWK = 'K' in castle,
                castleWQ = 'Q' in castle,
                castleBK = 'k' in castle,
                castleBQ = 'q' in castle,
                enPassantRow = epRow,
                enPassantCol = epCol,
                halfMoveClock = half,
                fullMoveNumber = full,
            )
        }.getOrNull()
    }
}

object ChessEngine {

    private val PIECE_VALUES = mapOf(
        'p' to 100,
        'n' to 320,
        'b' to 330,
        'r' to 500,
        'q' to 900,
        'k' to 20000,
    )

    // White-perspective Piece-Square Tables (center control & pawn advancement)
    private val PAWN_PST = intArrayOf(
        0, 0, 0, 0, 0, 0, 0, 0,
        50, 50, 50, 50, 50, 50, 50, 50,
        10, 10, 20, 30, 30, 20, 10, 10,
        5, 5, 10, 27, 27, 10, 5, 5,
        0, 0, 0, 24, 24, 0, 0, 0,
        5, -5, -10, 0, 0, -10, -5, 5,
        5, 10, 10, -20, -20, 10, 10, 5,
        0, 0, 0, 0, 0, 0, 0, 0,
    )

    private val KNIGHT_PST = intArrayOf(
        -50, -40, -30, -30, -30, -30, -40, -50,
        -40, -20, 0, 0, 0, 0, -20, -40,
        -30, 0, 12, 16, 16, 12, 0, -30,
        -30, 5, 16, 22, 22, 16, 5, -30,
        -30, 0, 16, 22, 22, 16, 0, -30,
        -30, 5, 12, 16, 16, 12, 5, -30,
        -40, -20, 0, 5, 5, 0, -20, -40,
        -50, -40, -30, -30, -30, -30, -40, -50,
    )

    private val BISHOP_PST = intArrayOf(
        -20, -10, -10, -10, -10, -10, -10, -20,
        -10, 5, 0, 0, 0, 0, 5, -10,
        -10, 10, 10, 10, 10, 10, 10, -10,
        -10, 0, 12, 12, 12, 12, 0, -10,
        -10, 5, 8, 12, 12, 8, 5, -10,
        -10, 0, 8, 10, 10, 8, 0, -10,
        -10, 0, 0, 0, 0, 0, 0, -10,
        -20, -10, -10, -10, -10, -10, -10, -20,
    )

    private val CENTER_BONUS = intArrayOf(
        -10, -5, -5, -5, -5, -5, -5, -10,
        -5, 0, 0, 0, 0, 0, 0, -5,
        -5, 0, 6, 8, 8, 6, 0, -5,
        -5, 0, 8, 12, 12, 8, 0, -5,
        -5, 0, 8, 12, 12, 8, 0, -5,
        -5, 0, 6, 8, 8, 6, 0, -5,
        -5, 0, 0, 0, 0, 0, 0, -5,
        -10, -5, -5, -5, -5, -5, -5, -10,
    )

    fun evaluate(pos: ChessPosition): Int {
        var score = 0
        for (r in 0..7) {
            for (c in 0..7) {
                val p = pos.board[r][c]
                if (p == '.') continue
                val isW = p in 'A'..'Z'
                val low = p.lowercaseChar()
                val base = PIECE_VALUES[low] ?: 0
                val idx = if (isW) r * 8 + c else (7 - r) * 8 + c
                val pst = when (low) {
                    'p' -> PAWN_PST[idx]
                    'n' -> KNIGHT_PST[idx]
                    'b' -> BISHOP_PST[idx]
                    'q', 'r' -> CENTER_BONUS[idx]
                    else -> 0
                }
                score += if (isW) (base + pst) else -(base + pst)
            }
        }
        return if (pos.whiteToMove) score else -score
    }

    private fun moveOrderScore(pos: ChessPosition, m: ChessMove): Int {
        val victim = pos.board[m.toRow][m.toCol]
        val attacker = pos.board[m.fromRow][m.fromCol]
        var s = 0
        if (victim != '.') {
            val vVal = PIECE_VALUES[victim.lowercaseChar()] ?: 0
            val aVal = PIECE_VALUES[attacker.lowercaseChar()] ?: 0
            s += 10_000 + vVal * 10 - aVal
        }
        if (m.promotion != null) s += 8_000 + (PIECE_VALUES[m.promotion] ?: 0)
        // Small center preference
        if (m.toRow in 2..5 && m.toCol in 2..5) s += 15
        return s
    }

    /** Runs fast Alpha-Beta Minimax search (capped at depth 1..4 for instant mobile responsiveness). */
    fun findBestMove(pos: ChessPosition, depth: Int = 3): ChessEvalResult {
        val safeDepth = depth.coerceIn(1, 4)
        val legal = pos.generateLegalMoves()
        if (legal.isEmpty()) {
            val status = if (pos.isInCheck(pos.whiteToMove)) "checkmate" else "stalemate"
            val score = if (status == "checkmate") -99_000 else 0
            return ChessEvalResult(null, score, safeDepth, 1, 0, status, emptyList())
        }

        var nodes = 0
        val pv = mutableListOf<String>()

        fun alphaBeta(state: ChessPosition, d: Int, alphaInit: Int, beta: Int): Pair<Int, ChessMove?> {
            nodes++
            if (d == 0) return evaluate(state) to null
            val moves = state.generateLegalMoves()
            if (moves.isEmpty()) {
                return if (state.isInCheck(state.whiteToMove)) (-90_000 - d) to null else 0 to null
            }
            val ordered = moves.sortedByDescending { moveOrderScore(state, it) }
            var alpha = alphaInit
            var bestMove: ChessMove? = ordered.first()
            var bestScore = Int.MIN_VALUE / 2
            for (m in ordered) {
                val child = state.applyMove(m)
                val (childScore, _) = alphaBeta(child, d - 1, -beta, -alpha)
                val score = -childScore
                if (score > bestScore) {
                    bestScore = score
                    bestMove = m
                }
                if (score > alpha) alpha = score
                if (alpha >= beta) break
            }
            return bestScore to bestMove
        }

        val (bestScore, bestMove) = alphaBeta(pos, safeDepth, -100_000, 100_000)
        // Extract short PV line
        if (bestMove != null) {
            var cur = pos
            var m: ChessMove? = bestMove
            repeat(safeDepth.coerceAtMost(3)) {
                if (m != null) {
                    pv += m!!.toUci()
                    cur = cur.applyMove(m!!)
                    val nextRes = if (cur.generateLegalMoves().isNotEmpty()) alphaBeta(cur, 1, -100_000, 100_000).second else null
                    m = nextRes
                }
            }
        }
        val status = if (pos.isInCheck(pos.whiteToMove)) "check" else "ok"
        return ChessEvalResult(
            bestMove = bestMove,
            scoreCp = bestScore,
            depthSearched = safeDepth,
            nodesEvaluated = nodes,
            legalMoveCount = legal.size,
            status = status,
            pvLine = pv,
        )
    }

    fun formatEvaluationReport(pos: ChessPosition, result: ChessEvalResult): String = buildString {
        val side = if (pos.whiteToMove) "White" else "Black"
        val bestStr = result.bestMove?.toUci() ?: "none"
        val pawns = result.scoreCp / 100.0
        appendLine("Side to move: $side | Status: ${result.status} | Legal moves: ${result.legalMoveCount}")
        appendLine("Best Move: **$bestStr** (eval ${"%.2f".format(pawns)} pawns, depth ${result.depthSearched}, ${result.nodesEvaluated} nodes)")
        if (result.pvLine.isNotEmpty()) appendLine("PV Line: ${result.pvLine.joinToString(" -> ")}")
        appendLine(pos.toAsciiBoard())
        appendLine("FEN: ${pos.toFen()}")
    }.trim()
}
