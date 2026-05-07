// Name: Prachi Dhola
// Z-ID: Z2049365

// Opcode.java

public enum Opcode {
    INCR(1),
    ADDI(2),
    ADDR(3),
    PUSHR(4),
    PUSHI(5),
    MOVI(6),
    MOVR(7),
    MOVMR(8),
    MOVRM(9),
    MOVMM(10),
    PRINTR(11),
    PRINTM(12),
    PRINTCR(13),
    PRINTCM(14),
    JMP(15),
    JMPI(16),
    JMPA(17),
    CMPI(18),
    CMPR(19),
    JLT(20),
    JLTI(21),
    JLTA(22),
    JGT(23),
    JGTI(24),
    JGTA(25),
    JE(26),
    JEI(27),
    JEA(28),
    CALL(29),
    CALLM(30),
    RET(31),
    EXIT(32),
    POPR(33),
    POPM(34),
    SLEEP(35),
    INPUT(36),
    INPUTC(37),
    SETPRIORITY(38),
    SETPRIORITYI(39),

    // --- Module 4: Shared Memory ---
    MAPSHAREDMEM(40),   // MapSharedMem rx, ry  -- map shared region rx, return start address in ry

    // --- Module 4: Locks ---
    ACQUIRELOCK(41),    // AcquireLock rx        -- acquire lock whose # is in rx
    ACQUIRELOCKI(42),   // AcquireLockI x        -- acquire lock # x (immediate)
    RELEASELOCK(43),    // ReleaseLock rx        -- release lock whose # is in rx
    RELEASELOCKI(44),   // ReleaseLockI x        -- release lock # x (immediate)

    // --- Module 4: Events ---
    SIGNALEVENT(45),    // SignalEvent rx        -- signal event whose # is in rx
    WAITEVENT(46),      // WaitEvent rx          -- wait for event whose # is in rx
    SIGNALEVENTX(47),   // SignalEventI #x       -- signal event #x (immediate)
    WAITEVENTX(48),     // WaitEventI #x         -- wait for event #x (immediate)

    // --- Module 5: Heap Allocation ---
    ALLOC(49),          // Alloc rx, ry          -- allocate rx bytes on heap, address goes in ry
    FREEMEMORY(50),     // FreeMemory rx         -- free memory at the address in rx

    // --- Process control ---
    TERMINATEPROCESS(51); // TerminateProcess rx -- terminate the process whose pid is in rx

    private int code;

    Opcode(int code) {
        this.code = code;
    }

    public int getCode() {
        return code;
    }

    // find opcode by its number
    public static Opcode fromCode(int code) {
        for (Opcode op : values()) {
            if (op.code == code) {
                return op;
            }
        }
        return null;
    }

    // find opcode by name
    public static Opcode fromString(String name) {
        // handle the assembly name aliases for events (spec uses I suffix)
        String upper = name.toUpperCase();
        if (upper.equals("SIGNALEVENTI")) return SIGNALEVENTX;
        if (upper.equals("WAITEVENTI"))   return WAITEVENTX;
        return valueOf(upper);
    }
}