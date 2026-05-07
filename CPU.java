// Name: Prachi Dhola
// Z-ID: Z2049365

// CPU.java

import java.util.Scanner;

public class CPU {
    // register numbers
    public static final int IP     = 11;  // instruction pointer
    public static final int PID    = 12;  // process id
    public static final int SP     = 13;  // stack pointer
    public static final int GLOBAL = 14;  // global memory start

    // the registers (we use index 1-14, ignore index 0)
    private int[] registers = new int[15];

    // flags
    private boolean signFlag = false;
    private boolean zeroFlag = false;

    // clock counter
    private long clock = 0;

    // memory manager
    private MemoryManager memory;

    // is cpu running?
    private boolean running = false;

    // for input
    private Scanner scanner = new Scanner(System.in);

    // --- Module 3 fields ---
    // set to true when SLEEP instruction is hit
    private boolean sleeping = false;
    // how many cycles to sleep
    private int sleepAmount = 0;
    // set to true when INPUT/INPUTC instruction is hit
    private boolean waitingForInput = false;

    // --- Module 4 fields ---
    // set to true when AcquireLock is hit and the lock is taken
    private boolean waitingForLock = false;
    // which lock number we are waiting on
    private int lockWaitNumber = -1;

    // set to true when WaitEvent is hit
    private boolean waitingForEvent = false;
    // which event number we are waiting on
    private int eventWaitNumber = -1;

    // set to true when MapSharedMem is hit (OS handles it)
    private boolean mappingSharedMem = false;
    // which shared region index to map
    private int sharedMemRegion = -1;
    // which register to write the result address into
    private int sharedMemResultReg = -1;

    // set to true when SignalEvent is hit
    private boolean signalingEvent = false;
    private int signalEventNumber = -1;

    // set to true when ReleaseLock is hit (OS handles wake-up)
    private boolean releasingLock = false;
    private int releaseLockNumber = -1;

    // --- Module 1 fix: SetPriority is handled by OS ---
    // set to true when SetPriority/SetPriorityI is hit
    private boolean settingPriority = false;
    private int newPriorityValue = -1;

    // --- Module 5 fields ---
    // set to true when Alloc is hit (OS handles the allocation)
    private boolean allocating = false;
    private int allocSize = 0;          // size in bytes (from rx)
    private int allocResultReg = -1;    // register that receives the address (ry)

    // set to true when FreeMemory is hit (OS handles freeing)
    private boolean freeing = false;
    private int freeAddress = 0;        // virtual address to free

    // --- Process control: TerminateProcess ---
    // set to true when TerminateProcess is hit (OS handles killing the target)
    private boolean terminating = false;
    private int terminateTargetPid = -1;

    public CPU(MemoryManager memory) {
        this.memory = memory;
    }

    // --- Module 3 accessors ---
    public boolean isSleeping()            { return sleeping; }
    public void    setSleeping(boolean v)  { sleeping = v; }
    public int     getSleepAmount()        { return sleepAmount; }
    public boolean isWaitingForInput()     { return waitingForInput; }
    public void    setWaitingForInput(boolean v) { waitingForInput = v; }

    // --- Module 4 accessors ---
    public boolean isWaitingForLock()      { return waitingForLock; }
    public void    setWaitingForLock(boolean v) { waitingForLock = v; }
    public int     getLockWaitNumber()     { return lockWaitNumber; }

    public boolean isWaitingForEvent()     { return waitingForEvent; }
    public void    setWaitingForEvent(boolean v) { waitingForEvent = v; }
    public int     getEventWaitNumber()    { return eventWaitNumber; }

    public boolean isMappingSharedMem()    { return mappingSharedMem; }
    public void    setMappingSharedMem(boolean v) { mappingSharedMem = v; }
    public int     getSharedMemRegion()    { return sharedMemRegion; }
    public int     getSharedMemResultReg() { return sharedMemResultReg; }

    public boolean isSignalingEvent()      { return signalingEvent; }
    public void    setSignalingEvent(boolean v) { signalingEvent = v; }
    public int     getSignalEventNumber()  { return signalEventNumber; }

    public boolean isReleasingLock()       { return releasingLock; }
    public void    setReleasingLock(boolean v) { releasingLock = v; }
    public int     getReleaseLockNumber()  { return releaseLockNumber; }

    // --- Module 1 fix: SetPriority accessors ---
    public boolean isSettingPriority()     { return settingPriority; }
    public void    setSettingPriority(boolean v) { settingPriority = v; }
    public int     getNewPriorityValue()   { return newPriorityValue; }

    // --- Module 5 accessors ---
    public boolean isAllocating()          { return allocating; }
    public void    setAllocating(boolean v) { allocating = v; }
    public int     getAllocSize()          { return allocSize; }
    public int     getAllocResultReg()     { return allocResultReg; }

    public boolean isFreeing()             { return freeing; }
    public void    setFreeing(boolean v)   { freeing = v; }
    public int     getFreeAddress()        { return freeAddress; }

    // --- TerminateProcess accessors ---
    public boolean isTerminating()         { return terminating; }
    public void    setTerminating(boolean v) { terminating = v; }
    public int     getTerminateTargetPid() { return terminateTargetPid; }

    // save CPU state into a PCB
    public void saveState(PCB pcb) {
        for (int i = 0; i < 15; i++) {
            pcb.registers[i] = registers[i];
        }
        pcb.signFlag = signFlag;
        pcb.zeroFlag = zeroFlag;
    }

    // restore CPU state from a PCB
    public void restoreState(PCB pcb) {
        for (int i = 0; i < 15; i++) {
            registers[i] = pcb.registers[i];
        }
        signFlag        = pcb.signFlag;
        zeroFlag        = pcb.zeroFlag;
        running         = true;
        sleeping        = false;
        waitingForInput = false;
        waitingForLock  = false;
        lockWaitNumber  = -1;
        waitingForEvent = false;
        eventWaitNumber = -1;
        mappingSharedMem    = false;
        sharedMemRegion     = -1;
        sharedMemResultReg  = -1;
        signalingEvent      = false;
        signalEventNumber   = -1;
        releasingLock       = false;
        releaseLockNumber   = -1;
        settingPriority     = false;
        newPriorityValue    = -1;
        allocating          = false;
        allocSize           = 0;
        allocResultReg      = -1;
        freeing             = false;
        freeAddress         = 0;
        terminating         = false;
        terminateTargetPid  = -1;
    }

    // execute exactly one instruction - used by OS scheduler
    // returns false if process should stop (EXIT hit)
    public boolean executeOne() {
        int ip = getIP();

        int opcodeNum = memory.readInt(ip);
        int arg1      = memory.readInt(ip + 4);
        int arg2      = memory.readInt(ip + 8);

        Opcode opcode = Opcode.fromCode(opcodeNum);

        boolean keepGoing = execute(opcode, arg1, arg2);

        clock++;
        return keepGoing;
    }

    public int getRegister(int num) {
        return registers[num];
    }

    public void setRegister(int num, int value) {
        registers[num] = value;
    }

    public int getIP() {
        return registers[IP];
    }

    public void setIP(int value) {
        registers[IP] = value;
    }

    public int getSP() {
        return registers[SP];
    }

    public void setSP(int value) {
        registers[SP] = value;
    }

    public int getPID() {
        return registers[PID];
    }

    public void setPID(int value) {
        registers[PID] = value;
    }

    public int getGlobal() {
        return registers[GLOBAL];
    }

    public void setGlobal(int value) {
        registers[GLOBAL] = value;
    }

    public long getClock() {
        return clock;
    }

    public boolean getSignFlag() {
        return signFlag;
    }

    public boolean getZeroFlag() {
        return zeroFlag;
    }

    // run a program - used by old single-program mode (Module 1/2)
    public void run(int startAddress, int stackTop) {
        setIP(startAddress);
        setSP(stackTop);
        running = true;

        while (running) {
            int ip        = getIP();
            int opcodeNum = memory.readInt(ip);
            int arg1      = memory.readInt(ip + 4);
            int arg2      = memory.readInt(ip + 8);
            Opcode opcode = Opcode.fromCode(opcodeNum);
            execute(opcode, arg1, arg2);
            clock++;
        }
    }

    // execute one instruction - returns false if we should stop
    private boolean execute(Opcode opcode, int arg1, int arg2) {
        int nextIP = getIP() + 12;

        switch (opcode) {
            case INCR:
                registers[arg1] = registers[arg1] + 1;
                break;

            case ADDI:
                registers[arg1] = registers[arg1] + arg2;
                break;

            case ADDR:
                registers[arg1] = registers[arg1] + registers[arg2];
                break;

            case PUSHR:
                setSP(getSP() - 4);
                memory.writeInt(getSP(), registers[arg1]);
                break;

            case PUSHI:
                setSP(getSP() - 4);
                memory.writeInt(getSP(), arg1);
                break;

            case MOVI:
                registers[arg1] = arg2;
                break;

            case MOVR:
                registers[arg1] = registers[arg2];
                break;

            case MOVMR:
                registers[arg1] = memory.readInt(registers[arg2]);
                break;

            case MOVRM:
                memory.writeInt(registers[arg1], registers[arg2]);
                break;

            case MOVMM:
                int val = memory.readInt(registers[arg2]);
                memory.writeInt(registers[arg1], val);
                break;

            case PRINTR:
                System.out.println(registers[arg1]);
                break;

            case PRINTM:
                System.out.println(memory.readInt(registers[arg1]));
                break;

            case PRINTCR:
                System.out.print((char) registers[arg1]);
                break;

            case PRINTCM:
                System.out.print((char) memory.readInt(registers[arg1]));
                break;

            case JMP:
                nextIP = getIP() + registers[arg1];
                break;

            case JMPI:
                nextIP = getIP() + arg1;
                break;

            case JMPA:
                nextIP = arg1;
                break;

            case CMPI:
                int diff = registers[arg1] - arg2;
                signFlag = (diff < 0);
                zeroFlag = (diff == 0);
                break;

            case CMPR:
                int diff2 = registers[arg1] - registers[arg2];
                signFlag = (diff2 < 0);
                zeroFlag = (diff2 == 0);
                break;

            case JLT:
                if (signFlag) nextIP = getIP() + registers[arg1];
                break;

            case JLTI:
                if (signFlag) nextIP = getIP() + arg1;
                break;

            case JLTA:
                if (signFlag) nextIP = arg1;
                break;

            case JGT:
                if (!signFlag && !zeroFlag) nextIP = getIP() + registers[arg1];
                break;

            case JGTI:
                if (!signFlag && !zeroFlag) nextIP = getIP() + arg1;
                break;

            case JGTA:
                if (!signFlag && !zeroFlag) nextIP = arg1;
                break;

            case JE:
                if (zeroFlag) nextIP = getIP() + registers[arg1];
                break;

            case JEI:
                if (zeroFlag) nextIP = getIP() + arg1;
                break;

            case JEA:
                if (zeroFlag) nextIP = arg1;
                break;

            case CALL:
                setSP(getSP() - 4);
                memory.writeInt(getSP(), getIP() + 12);
                nextIP = getIP() + registers[arg1];
                break;

            case CALLM:
                setSP(getSP() - 4);
                memory.writeInt(getSP(), getIP() + 12);
                nextIP = getIP() + memory.readInt(registers[arg1]);
                break;

            case RET:
                nextIP = memory.readInt(getSP());
                setSP(getSP() + 4);
                break;

            case EXIT:
                running = false;
                setIP(nextIP);
                return false;

            case POPR:
                registers[arg1] = memory.readInt(getSP());
                setSP(getSP() + 4);
                break;

            case POPM:
                memory.writeInt(registers[arg1], memory.readInt(getSP()));
                setSP(getSP() + 4);
                break;

            case SLEEP:
                setIP(nextIP);
                sleepAmount = registers[arg1];
                sleeping    = true;
                return true;

            case INPUT:
                setIP(nextIP);
                waitingForInput = true;
                return true;

            case INPUTC:
                setIP(nextIP);
                waitingForInput = true;
                return true;

            case SETPRIORITY:
                // arg1 = register holding the new priority
                setIP(nextIP);
                newPriorityValue = registers[arg1];
                settingPriority  = true;
                return true;

            case SETPRIORITYI:
                // arg1 = immediate new priority
                setIP(nextIP);
                newPriorityValue = arg1;
                settingPriority  = true;
                return true;

            // --------------------------------------------------
            // Module 4: Shared Memory
            // --------------------------------------------------
            case MAPSHAREDMEM:
                // arg1 = register holding the shared region index
                // arg2 = register to receive the start virtual address
                // Advance IP first; OS will fill in the result register
                setIP(nextIP);
                sharedMemRegion    = registers[arg1];
                sharedMemResultReg = arg2;
                mappingSharedMem   = true;
                return true;

            // --------------------------------------------------
            // Module 4: Locks
            // --------------------------------------------------
            case ACQUIRELOCK:
                // arg1 = register holding lock number
                setIP(nextIP);
                lockWaitNumber = registers[arg1];
                waitingForLock = true;
                return true;

            case ACQUIRELOCKI:
                // arg1 = immediate lock number
                setIP(nextIP);
                lockWaitNumber = arg1;
                waitingForLock = true;
                return true;

            case RELEASELOCK:
                // arg1 = register holding lock number
                setIP(nextIP);
                releaseLockNumber = registers[arg1];
                releasingLock     = true;
                return true;

            case RELEASELOCKI:
                // arg1 = immediate lock number
                setIP(nextIP);
                releaseLockNumber = arg1;
                releasingLock     = true;
                return true;

            // --------------------------------------------------
            // Module 4: Events
            // --------------------------------------------------
            case SIGNALEVENT:
                // arg1 = register holding event number
                setIP(nextIP);
                signalEventNumber = registers[arg1];
                signalingEvent    = true;
                return true;

            case SIGNALEVENTX:
                // arg1 = immediate event number
                setIP(nextIP);
                signalEventNumber = arg1;
                signalingEvent    = true;
                return true;

            case WAITEVENT:
                // arg1 = register holding event number
                setIP(nextIP);
                eventWaitNumber = registers[arg1];
                waitingForEvent = true;
                return true;

            case WAITEVENTX:
                // arg1 = immediate event number
                setIP(nextIP);
                eventWaitNumber = arg1;
                waitingForEvent = true;
                return true;

            // --------------------------------------------------
            // Module 5: Heap Allocation
            // --------------------------------------------------
            case ALLOC:
                // arg1 = register holding the size in bytes
                // arg2 = register that receives the allocated address
                setIP(nextIP);
                allocSize       = registers[arg1];
                allocResultReg  = arg2;
                allocating      = true;
                return true;

            case FREEMEMORY:
                // arg1 = register holding the address to free
                setIP(nextIP);
                freeAddress = registers[arg1];
                freeing     = true;
                return true;

            case TERMINATEPROCESS:
                // arg1 = register holding the pid of the process to terminate
                setIP(nextIP);
                terminateTargetPid = registers[arg1];
                terminating        = true;
                return true;

            default:
                System.out.println("Unknown opcode: " + opcode);
                running = false;
                setIP(nextIP);
                return false;
        }

        setIP(nextIP);
        return true;
    }

    public void reset() {
        for (int i = 0; i < 15; i++) {
            registers[i] = 0;
        }
        signFlag            = false;
        zeroFlag            = false;
        clock               = 0;
        running             = false;
        sleeping            = false;
        sleepAmount         = 0;
        waitingForInput     = false;
        waitingForLock      = false;
        lockWaitNumber      = -1;
        waitingForEvent     = false;
        eventWaitNumber     = -1;
        mappingSharedMem    = false;
        sharedMemRegion     = -1;
        sharedMemResultReg  = -1;
        signalingEvent      = false;
        signalEventNumber   = -1;
        releasingLock       = false;
        releaseLockNumber   = -1;
        settingPriority     = false;
        newPriorityValue    = -1;
        allocating          = false;
        allocSize           = 0;
        allocResultReg      = -1;
        freeing             = false;
        freeAddress         = 0;
        terminating         = false;
        terminateTargetPid  = -1;
    }

    public boolean isRunning() {
        return running;
    }

    public void stop() {
        running = false;
    }
}