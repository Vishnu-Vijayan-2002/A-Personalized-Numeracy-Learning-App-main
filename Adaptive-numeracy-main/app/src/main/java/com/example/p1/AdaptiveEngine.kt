package com.example.p1

import kotlin.math.ln

class AdaptiveEngine {

    val student = StudentModel()

    private val fpr  = 0.001
    private val beta = CUSUMDetector.thresholdFromFPR(fpr)  // ≈ 6.9

    private val bandit         = KLUCBBandit()
    private val cusumDetectors = mutableMapOf<Int, CUSUMDetector>()
    private var ts             = 0
    private var currentKC      = -1

    // ── Assessment Mode (Knowledge Boundary Algorithm) ────────────────────────
    private var assessmentActive:   Boolean = false
    private var assessmentResponse: String  = ""
    private var assessmentOp:       String? = null

    // Active operation set — set by MainActivity before generateQuestion()
    // Defaults to addition only; updated when user selects operations.
    var activeOps: Set<String> = setOf("+")

    // ── Focus mode ────────────────────────────────────────────────────────────
    private var focusKC:            Int? = null
    private var focusQuestionCount: Int  = 0
    private var consecutiveWrong:   Int  = 0
    private val MIN_FOCUS                = 5
    private val FRUSTRATION_LIMIT        = 12

    fun getMasteredKCs(): List<Int> = student.kcStates.filter { it.value == KCState.LEARNED }.map { it.key }

    private fun applyAssessmentTerminal(terminal: BoundaryState.Terminal) {
        assessmentActive = false
        // Mark solvable KCs as mastered
        terminal.solvable.forEach { kcId ->
            if (kcId != 0) student.setMastered(kcId)
        }
        // Reset bandit/cusum for the new state
        bandit.activeArms().forEach { id -> bandit.removeArm(id) }
        cusumDetectors.clear()
        initZPD()
    }

    var correctAnswer: Int = 0
        private set

    // ── ZPD / arm initialisation ──────────────────────────────────────────────
    fun initZPD() {
        // Start assessment if no KCs mastered for the primary active op (+ or -)
        if (getMasteredKCs().isEmpty()) {
            if ("+" in activeOps) {
                startAssessment("+")
            } else if ("-" in activeOps) {
                startAssessment("-")
            }
        }
        
        if (!assessmentActive) {
            for (kcId in KnowledgeRepository.getZPD(student, activeOps)) addArmIfNeeded(kcId)
        }
    }

    private fun startAssessment(op: String) {
        assessmentActive   = true
        assessmentResponse = ""
        assessmentOp       = op
        println("🚀 Starting Assessment Phase for [$op]")
    }

    private fun addArmIfNeeded(kcId: Int) {
        if (!bandit.hasArm(kcId)) {
            bandit.addArm(kcId, ts)
            cusumDetectors[kcId] = CUSUMDetector(
                pg        = KnowledgeRepository.getGuessProb(kcId),
                ps        = KnowledgeRepository.getSlipProb(kcId),
                threshold = beta
            )
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // generateQuestion
    // ─────────────────────────────────────────────────────────────────────────
    fun generateQuestion(): Pair<String, List<Int>> {
        if (assessmentActive) {
            val state = if (assessmentOp == "+") {
                BoundaryDetector.getAdditionState(assessmentResponse)
            } else {
                BoundaryDetector.getSubtractionState(assessmentResponse)
            }

            if (state is BoundaryState.Ask) {
                currentKC = state.kcId
            } else if (state is BoundaryState.Terminal) {
                applyAssessmentTerminal(state)
            }
        }

        if (!assessmentActive) {
            val zpd = KnowledgeRepository.getZPD(student, activeOps)
            for (kcId in zpd) addArmIfNeeded(kcId)

            // Prune arms that are no longer in the ZPD for the active ops
            val validIds = zpd.toSet()
            bandit.activeArms().minus(validIds).forEach { staleId ->
                bandit.removeArm(staleId)
                cusumDetectors.remove(staleId)
            }

            if (bandit.activeArms().isEmpty()) {
                return Pair("🎉 All concepts mastered!", listOf(0, 0, 0, 0))
            }

            currentKC = chooseKC(zpd)
        }

        val isSub = KnowledgeRepository.isSubtraction(currentKC)
        val isMul = KnowledgeRepository.isMultiplication(currentKC)
        val isDiv = KnowledgeRepository.isDivision(currentKC)

        val (num1, num2) = generateNumbersForKC(currentKC)

        correctAnswer = when {
            isSub -> num1 - num2
            isMul -> num1 * num2
            isDiv -> num1 / num2
            else  -> num1 + num2
        }

        val op = when {
            isSub -> "−"
            isMul -> "×"
            isDiv -> "÷"
            else  -> "+"
        }
        val question = "$num1 $op $num2 = ?"

        // Misconception-based distractors — defeats last-digit shortcuts
        val distractors = generateDistractors(correctAnswer, num1, num2, currentKC)
        val options = (listOf(correctAnswer) + distractors).distinct().shuffled()
        return Pair(question, options)
    }

    // ─────────────────────────────────────────────────────────────────────────
    // submitAnswer
    // ─────────────────────────────────────────────────────────────────────────
    fun submitAnswer(selected: Int): String {
        val isCorrect = selected == correctAnswer
        ts++

        if (assessmentActive) {
            assessmentResponse += if (isCorrect) "1" else "0"
            println("[ASSESSMENT] Response: $assessmentResponse")
            
            // Check if terminal now
            val state = if (assessmentOp == "+") {
                BoundaryDetector.getAdditionState(assessmentResponse)
            } else {
                BoundaryDetector.getSubtractionState(assessmentResponse)
            }
            if (state is BoundaryState.Terminal) {
                applyAssessmentTerminal(state)
            }
        } else {
            bandit.update(currentKC, isCorrect)
            student.bktUpdateBelief(currentKC, isCorrect)

            val mastered = cusumDetectors[currentKC]?.update(isCorrect) ?: false

            if (mastered) {
                onMastery(currentKC)
            } else {
                updateFocusTracking(isCorrect)
            }
        }

        val stat = cusumDetectors[currentKC]?.getStatistic() ?: 0.0
        val prog = cusumDetectors[currentKC]?.getProgress()  ?: 0.0
        println(
            "[KC $currentKC ${KnowledgeRepository.components[currentKC]?.name}] " +
                    "${if (isCorrect) "✓" else "✗"}  " +
                    "CUSUM=${"%.2f".format(stat)}/${"%.2f".format(beta)} " +
                    "(${"%.0f".format(prog * 100)}%)  " +
                    "focus_q=$focusQuestionCount  consec_wrong=$consecutiveWrong"
        )

        return if (isCorrect) "Correct! 🎉" else "Wrong! The answer was $correctAnswer"
    }

    // ─────────────────────────────────────────────────────────────────────────
    // onMastery
    // ─────────────────────────────────────────────────────────────────────────
    private fun onMastery(kcId: Int) {
        student.setMastered(kcId)
        bandit.removeArm(kcId)
        cusumDetectors.remove(kcId)
        focusKC            = null
        focusQuestionCount = 0
        consecutiveWrong   = 0
        println("✅ MASTERED KC $kcId: ${KnowledgeRepository.components[kcId]?.name}")
        for (newKc in KnowledgeRepository.getZPD(student, activeOps)) addArmIfNeeded(newKc)
    }

    // ─────────────────────────────────────────────────────────────────────────
    // chooseKC
    // ─────────────────────────────────────────────────────────────────────────
    private fun chooseKC(zpd: List<Int>): Int {
        val focus = focusKC
        if (focus != null &&
            focus in zpd &&
            bandit.hasArm(focus) &&
            focusQuestionCount < MIN_FOCUS) {
            focusQuestionCount++
            return focus
        }
        val selected       = bandit.selectConcept(zpd)
        focusKC            = selected
        focusQuestionCount = 1
        consecutiveWrong   = 0
        return selected
    }

    private fun updateFocusTracking(correct: Boolean) {
        if (!correct) {
            consecutiveWrong++
            if (consecutiveWrong >= FRUSTRATION_LIMIT) {
                println("⚠️ Frustration exit on KC $currentKC after $consecutiveWrong wrong")
                focusKC            = null
                focusQuestionCount = 0
                consecutiveWrong   = 0
            }
        } else {
            consecutiveWrong = 0
        }
    }

    fun getCurrentKCName(): String =
        KnowledgeRepository.components[currentKC]?.name ?: "?"

    fun getMasteryProgress(kcId: Int): Double =
        cusumDetectors[kcId]?.getProgress() ?: 0.0

    // ─────────────────────────────────────────────────────────────────────────
    // Misconception-based distractor generation
    // ─────────────────────────────────────────────────────────────────────────
    private fun generateDistractors(correct: Int, num1: Int, num2: Int, kcId: Int): List<Int> {
        val isSub = KnowledgeRepository.isSubtraction(kcId)
        val isMul = KnowledgeRepository.isMultiplication(kcId)
        val isDiv = KnowledgeRepository.isDivision(kcId)

        val candidates = mutableSetOf<Int>()

        // 1. CARRY / BORROW ERROR
        if (!isMul && !isDiv) {
            candidates.add(correct + 10)
            candidates.add(correct - 10)
        }

        // 2. REVERSED OPERATION
        if (!isMul && !isDiv) {
            val reversed = if (isSub) num1 + num2 else (num1 - num2)
            if (reversed >= 0) candidates.add(reversed)
        }

        // 3. SAME LAST DIGIT TRAP
        candidates.add(correct + 10)
        candidates.add(correct - 10)
        candidates.add(correct + 20)
        candidates.add(correct - 20)

        // 4. OFF-BY-ONE
        candidates.add(correct + 1)
        candidates.add(correct - 1)

        // 5. DIGIT SWAP
        if (correct >= 10) {
            val tens = (correct / 10) % 10
            val ones = correct % 10
            if (tens != ones) {
                val swapped = (correct / 100) * 100 + ones * 10 + tens
                candidates.add(swapped)
            }
        }

        // 6. MULTIPLICATION / DIVISION NEIGHBOR
        if (isMul) {
            candidates.add(num1 * (num2 + 1))
            candidates.add(num1 * (num2 - 1))
            candidates.add((num1 + 1) * num2)
        }
        if (isDiv && num2 != 0) {
            candidates.add(num1 / num2 + 1)
            candidates.add(num1 / num2 - 1)
            if (num2 > 0) candidates.add(num2)
        }

        // Filter out correct answer and negatives
        val filtered = candidates
            .filter { it != correct && it >= 0 }
            .toList()
            .shuffled()

        // Pick 3: ensure at least 1 shares last digit with correct
        val lastDigit = correct % 10
        val sameLD = filtered.filter { it % 10 == lastDigit }
        val diffLD = filtered.filter { it % 10 != lastDigit }

        val result = mutableListOf<Int>()
        if (sameLD.isNotEmpty()) result.add(sameLD.first())
        for (d in diffLD) { if (result.size >= 3) break; if (d !in result) result.add(d) }
        for (d in filtered) { if (result.size >= 3) break; if (d !in result) result.add(d) }

        // Fallback
        var off = 2
        while (result.size < 3) {
            val fb = (correct + off).coerceAtLeast(0)
            if (fb != correct && fb !in result) result.add(fb)
            off += 3
        }

        return result.take(3)
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Problem generation
    //
    // ADDITION (ids 1–10):
    //  1  = 1A    : 1d + 1d, no carry
    //  2  = 2A2   : 2d + 2d, no carry
    //  3  = 1AC   : 1d + 1d, with carry
    //  4  = 2A1   : 2d + 1d, no carry
    //  5  = 2A1C  : 2d + 1d, with carry
    //  6  = 2A2C  : 2d + 2d, with carry
    //  7  = 3A    : 3d + 3d, no carry
    //  8  = 3AC   : 3d + 3d, exactly 1 carry
    //  9  = 3AC2  : 3d + 3d, exactly 2 carries
    //  10 = 3AC3  : 3d + 3d, 3 carries
    //
    // SUBTRACTION (ids 11–18):
    //  11 = 1S    : 1d − 1d, no borrow  (a > b, result > 0)
    //  12 = 2S1   : 2d − 1d, no borrow
    //  13 = 2S1B  : 2d − 1d, with borrow
    //  14 = 2S2   : 2d − 2d, no borrow
    //  15 = 2S2B  : 2d − 2d, with borrow
    //  16 = 3S    : 3d − 3d, no borrow
    //  17 = 3SB   : 3d − 3d, exactly 1 borrow column
    //  18 = 3SB2  : 3d − 3d, exactly 2 borrow columns
    // ─────────────────────────────────────────────────────────────────────────
    private fun generateNumbersForKC(kcId: Int): Pair<Int, Int> {

        fun nDigit(n: Int): Int {
            val lo = Math.pow(10.0, (n - 1).toDouble()).toInt()
            val hi = Math.pow(10.0, n.toDouble()).toInt() - 1
            return (lo..hi).random()
        }

        // ── Addition helpers ──────────────────────────────────────────────────
        fun hasCarry(a: Int, b: Int): Boolean {
            var x = a; var y = b
            while (x > 0 || y > 0) {
                if ((x % 10) + (y % 10) >= 10) return true
                x /= 10; y /= 10
            }
            return false
        }

        fun carryCount(a: Int, b: Int): Int {
            var x = a; var y = b; var c = 0
            while (x > 0 || y > 0) {
                if ((x % 10) + (y % 10) >= 10) c++
                x /= 10; y /= 10
            }
            return c
        }

        // ── Subtraction helpers ───────────────────────────────────────────────
        // A "borrow" occurs in column i when the top digit < the bottom digit.
        fun hasBorrow(a: Int, b: Int): Boolean {
            var x = a; var y = b
            while (x > 0 || y > 0) {
                if ((x % 10) < (y % 10)) return true
                x /= 10; y /= 10
            }
            return false
        }

        fun borrowCount(a: Int, b: Int): Int {
            var x = a; var y = b; var c = 0
            while (x > 0 || y > 0) {
                if ((x % 10) < (y % 10)) c++
                x /= 10; y /= 10
            }
            return c
        }

        // ── Multiplication helpers ────────────────────────────────────────────
        fun hasMulCarry(a: Int, b: Int): Boolean {
            // Check if any digit multiplication causes a carry to the next column
            // (Simplified: check if digit-wise multiply > 9 or adding carry > 9)
            var carry = 0
            var tempA = a
            while (tempA > 0) {
                val prod = (tempA % 10) * b + carry
                if (prod >= 10) return true
                carry = prod / 10
                tempA /= 10
            }
            return carry > 0
        }

        return when (kcId) {

            // ── ADDITION ─────────────────────────────────────────────────────

            // 1A — 1-digit + 1-digit, no carry
            1 -> {
                var a: Int; var b: Int
                do { a = (1..9).random(); b = (1..9).random() } while (a + b >= 10)
                Pair(a, b)
            }

            // 2A2 — 2-digit + 2-digit, no carry
            2 -> {
                var a: Int; var b: Int
                do { a = nDigit(2); b = nDigit(2) } while (hasCarry(a, b))
                Pair(a, b)
            }

            // 1AC — 1-digit + 1-digit, with carry
            3 -> {
                var a: Int; var b: Int
                do { a = (1..9).random(); b = (1..9).random() } while (a + b < 10)
                Pair(a, b)
            }

            // 2A1 — 2-digit + 1-digit, no carry
            4 -> {
                var a: Int; var b: Int
                do { a = nDigit(2); b = (1..9).random() } while (hasCarry(a, b))
                Pair(a, b)
            }

            // 2A1C — 2-digit + 1-digit, with carry
            5 -> {
                var a: Int; var b: Int
                do { a = nDigit(2); b = (1..9).random() } while (!hasCarry(a, b))
                Pair(a, b)
            }

            // 2A2C — 2-digit + 2-digit, with carry
            6 -> {
                var a: Int; var b: Int
                do { a = nDigit(2); b = nDigit(2) } while (!hasCarry(a, b))
                Pair(a, b)
            }

            // 3A — 3-digit + 3-digit, no carry
            7 -> {
                var a: Int; var b: Int
                do { a = nDigit(3); b = nDigit(3) } while (hasCarry(a, b))
                Pair(a, b)
            }

            // 3AC — 3-digit + 3-digit, exactly 1 carry column
            8 -> {
                var a: Int; var b: Int
                do { a = nDigit(3); b = nDigit(3) } while (carryCount(a, b) != 1)
                Pair(a, b)
            }

            // 3AC2 — 3-digit + 3-digit, exactly 2 carry columns
            9 -> {
                var a: Int; var b: Int
                do { a = nDigit(3); b = nDigit(3) } while (carryCount(a, b) != 2)
                Pair(a, b)
            }

            // 3AC3 — 3-digit + 3-digit, all 3 carry columns
            10 -> {
                var a: Int; var b: Int
                do { a = nDigit(3); b = nDigit(3) } while (carryCount(a, b) < 3)
                Pair(a, b)
            }

            // ── SUBTRACTION ──────────────────────────────────────────────────

            // 1S — 1-digit − 1-digit, no borrow (a > b, result ≥ 1)
            11 -> {
                var a: Int; var b: Int
                do { a = (2..9).random(); b = (1..9).random() } while (a <= b)
                Pair(a, b)
            }

            // 2S1 — 2-digit − 1-digit, no borrow
            12 -> {
                var a: Int; var b: Int
                do { a = nDigit(2); b = (1..9).random() } while (hasBorrow(a, b) || a - b <= 0)
                Pair(a, b)
            }

            // 2S1B — 2-digit − 1-digit, with borrow
            13 -> {
                var a: Int; var b: Int
                do { a = nDigit(2); b = (1..9).random() } while (!hasBorrow(a, b) || a - b <= 0)
                Pair(a, b)
            }

            // 2S2 — 2-digit − 2-digit, no borrow (a > b)
            14 -> {
                var a: Int; var b: Int
                do { a = nDigit(2); b = nDigit(2) } while (hasBorrow(a, b) || a <= b)
                Pair(a, b)
            }

            // 2S2B — 2-digit − 2-digit, with borrow (a > b)
            15 -> {
                var a: Int; var b: Int
                do { a = nDigit(2); b = nDigit(2) } while (!hasBorrow(a, b) || a <= b)
                Pair(a, b)
            }

            // 3S — 3-digit − 3-digit, no borrow (a > b)
            16 -> {
                var a: Int; var b: Int
                do { a = nDigit(3); b = nDigit(3) } while (hasBorrow(a, b) || a <= b)
                Pair(a, b)
            }

            // 3SB — 3-digit − 3-digit, exactly 1 borrow column (a > b)
            17 -> {
                var a: Int; var b: Int
                do { a = nDigit(3); b = nDigit(3) } while (borrowCount(a, b) != 1 || a <= b)
                Pair(a, b)
            }

            // 3SB2 — 3-digit − 3-digit, exactly 2 borrow columns (a > b)
            18 -> {
                var a: Int; var b: Int
                do { a = nDigit(3); b = nDigit(3) } while (borrowCount(a, b) != 2 || a <= b)
                Pair(a, b)
            }

            // ── MULTIPLICATION ───────────────────────────────────────────────

            // 1M: 1-digit × 1-digit (small: 2-5)
            19 -> {
                Pair((2..5).random(), (2..5).random())
            }

            // 1M2: 1-digit × 1-digit (large: 6-9)
            20 -> {
                Pair((6..9).random(), (2..9).random())
            }

            // 2M1: 2-digit × 1-digit, no carry
            21 -> {
                var a: Int; var b: Int
                do { a = nDigit(2); b = (2..9).random() } while (hasMulCarry(a, b))
                Pair(a, b)
            }

            // 2M1C: 2-digit × 1-digit, with carry
            22 -> {
                var a: Int; var b: Int
                do { a = nDigit(2); b = (2..9).random() } while (!hasMulCarry(a, b))
                Pair(a, b)
            }

            // 2M2: 2-digit × 2-digit
            23 -> {
                Pair(nDigit(2), nDigit(2))
            }

            // 3M1: 3-digit × 1-digit
            24 -> {
                Pair(nDigit(3), (2..9).random())
            }

            // 3M2: 3-digit × 2-digit
            25 -> {
                Pair(nDigit(3), nDigit(2))
            }

            // ── DIVISION ─────────────────────────────────────────────────────

            // 1D: 1-digit / 1-digit (exact, res 2-9)
            26 -> {
                val b = (2..9).random()
                val res = (2..9).random()
                Pair(b * res, b)
            }

            // 2D1: 2-digit / 1-digit (exact, res 2-9)
            27 -> {
                var b: Int; var res: Int; var a: Int
                do {
                    b = (2..9).random()
                    res = (2..9).random()
                    a = b * res
                } while (a < 10)
                Pair(a, b)
            }

            // 2D1L: 2-digit / 1-digit (exact, res 10-20)
            28 -> {
                var b: Int; var res: Int; var a: Int
                do {
                    b = (2..9).random()
                    res = (10..20).random()
                    a = b * res
                } while (a >= 100)
                Pair(a, b)
            }

            // 2D2: 2-digit / 2-digit (exact, res 2-9)
            29 -> {
                var b: Int; var res: Int; var a: Int
                do {
                    b = nDigit(2)
                    res = (2..9).random()
                    a = b * res
                } while (a >= 100)
                Pair(a, b)
            }

            // 3D1: 3-digit / 1-digit (exact, res 10-100)
            30 -> {
                var b: Int; var res: Int; var a: Int
                do {
                    b = (2..9).random()
                    res = (10..99).random()
                    a = b * res
                } while (a < 100 || a >= 1000)
                Pair(a, b)
            }

            // 3D2: 3-digit / 2-digit (exact, res 2-20)
            31 -> {
                var b: Int; var res: Int; var a: Int
                do {
                    b = nDigit(2)
                    res = (2..20).random()
                    a = b * res
                } while (a < 100 || a >= 1000)
                Pair(a, b)
            }

            else -> Pair(1, 1)
        }
    }

    // Keep the class-level hasCarry used only by the duplicate at the bottom of the
    // original file — now removed. The local fun inside generateNumbersForKC covers it.
}