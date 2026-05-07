// Name: Prachi Dhola
// Z-ID: Z2049365

// OperatingSystem.java

import java.io.*;
import java.util.*;

public class OperatingSystem {

    // memory size - now passed in from command line per spec
    // (no longer hardcoded - this is the virtual memory size)
    private int totalMemory;

    // Spec sizes (from project feature list and Module 5):
    //   global data = 512 bytes
    //   heap        = 512 bytes
    //   initial stack = 4 bytes (it grows as needed)
    private static final int DATA_SIZE     = 512;
    private static final int HEAP_SIZE     = 512;
    private static final int STACK_INITIAL = 4;

    // --- Module 4: locks ---
    // 10 OS-level locks (index 0-9 internally, but spec says lock numbers 1-10)
    // lockOwner[i] = PID of the process holding lock i, or -1 if free
    private static final int NUM_LOCKS = 10;
    private int[] lockOwner;

    // --- Module 4: events ---
    // 10 OS-level events (index 0-9 internally, event numbers 1-10)
    // true = Signaled, false = NonSignaled
    private static final int NUM_EVENTS = 10;
    private boolean[] eventSignaled;

    private MemoryManager memory;
    private CPU           cpu;

    // list of all processes (package-private so main() can tag the idle process)
    ArrayList<PCB> processes;

    // the idle process (loaded automatically from test2.txt)
    PCB idle;

    // next PID to assign
    private int nextPID;

    // total system clock cycles
    private long systemClock;

    // for reading keyboard input
    private Scanner scanner;

    public OperatingSystem(int vmSize, int pageSize) {
        this.totalMemory = vmSize;
        memory     = new MemoryManager(vmSize, pageSize);
        cpu        = new CPU(memory);
        processes  = new ArrayList<PCB>();
        nextPID    = 1;
        systemClock = 0;
        scanner    = new Scanner(System.in);
        idle       = null;

        // initialize locks: all free
        lockOwner = new int[NUM_LOCKS];
        for (int i = 0; i < NUM_LOCKS; i++) {
            lockOwner[i] = -1;
        }

        // initialize events: all NonSignaled
        eventSignaled = new boolean[NUM_EVENTS];
        for (int i = 0; i < NUM_EVENTS; i++) {
            eventSignaled[i] = false;
        }
    }

    // -------------------------------------------------------
    // Load a program file and create a PCB for it
    // -------------------------------------------------------
    public void createProcess(String filename, int priority, int quantum) {
        try {
            Program program  = new Program(filename);
            byte[] code      = program.getMachineCode();
            int codeSize     = program.getCodeSize();
            int pageSize     = memory.getPageSize();

            int codePages  = (codeSize  + pageSize - 1) / pageSize;
            int dataPages  = (DATA_SIZE + pageSize - 1) / pageSize;
            int heapPages  = (HEAP_SIZE + pageSize - 1) / pageSize;
            int stackPages = (STACK_INITIAL + pageSize - 1) / pageSize;
            // make sure we always have at least 1 stack page even though spec
            // says "stack of 4 bytes" - the page is the unit of allocation
            if (stackPages < 1) stackPages = 1;
            int totalPages = codePages + dataPages + heapPages + stackPages;

            int codeStart = 0;
            int dataStart = codePages * pageSize;
            int heapStart = dataStart + DATA_SIZE;
            int stackTop  = heapStart + HEAP_SIZE + STACK_INITIAL;

            PCB pcb = new PCB(nextPID, filename, priority, quantum);
            nextPID++;

            pcb.codeSize          = codeSize;
            pcb.dataSize          = DATA_SIZE;
            pcb.startOfHeap       = heapStart;
            pcb.endOfHeap         = heapStart;
            pcb.processMemorySize = stackTop;
            pcb.stackSize         = STACK_INITIAL;
            pcb.codeStart         = codeStart;
            pcb.dataStart         = dataStart;
            pcb.stackTop          = stackTop;
            pcb.numPages          = totalPages;

            pcb.workingSetPages = new int[totalPages];
            for (int i = 0; i < totalPages; i++) {
                pcb.workingSetPages[i] = -1;
            }

            // allocate pages for code and load code
            for (int i = 0; i < codePages; i++) {
                int physPage = memory.allocatePage();
                if (physPage == -1) {
                    System.out.println("Error: out of memory for " + filename);
                    return;
                }
                memory.setPageMapping(i, physPage);
                pcb.workingSetPages[i] = physPage;

                int offset = i * pageSize;
                int length = pageSize;
                if (offset + length > codeSize) {
                    length = codeSize - offset;
                }
                memory.loadToPhysicalPage(physPage, code, offset, length);
            }

            // allocate pages for data, heap, stack
            for (int i = codePages; i < totalPages; i++) {
                int physPage = memory.allocatePage();
                if (physPage != -1) {
                    memory.setPageMapping(i, physPage);
                    pcb.workingSetPages[i] = physPage;
                }
            }

            pcb.registers[CPU.IP]     = codeStart;
            pcb.registers[CPU.PID]    = pcb.processId;   // r12 = process id
            pcb.registers[CPU.SP]     = stackTop;
            pcb.registers[CPU.GLOBAL] = dataStart;

            pcb.state = PCB.STATE_READY;
            processes.add(pcb);

            System.out.println("Loaded: " + filename + "  PID=" + pcb.processId
                + "  Priority=" + priority + "  Quantum=" + quantum);
            System.out.println("  Code:  " + codeStart + " to " + (codeStart + codeSize - 1));
            System.out.println("  Data:  " + dataStart + " to " + (dataStart + DATA_SIZE - 1));
            System.out.println("  Heap:  " + heapStart + " to " + (heapStart + HEAP_SIZE - 1));
            System.out.println("  Stack: top=" + stackTop);

        } catch (IOException e) {
            System.out.println("Error loading " + filename + ": " + e.getMessage());
        }
    }

    // -------------------------------------------------------
    // Pick the highest-priority READY process
    // -------------------------------------------------------
    private PCB pickNextProcess() {
        PCB best = null;
        for (int i = 0; i < processes.size(); i++) {
            PCB pcb = processes.get(i);
            if (pcb.state == PCB.STATE_READY) {
                if (best == null || pcb.priority > best.priority) {
                    best = pcb;
                }
            }
        }
        return best;
    }

    // -------------------------------------------------------
    // Switch the CPU to run a different process
    // -------------------------------------------------------
    private void switchTo(PCB next) {
        next.state = PCB.STATE_RUNNING;
        cpu.restoreState(next);

        // Module 3 fix: wipe the page table first so the new process can't
        // see any of the previous process's mappings.
        memory.clearPageTable();
        for (int i = 0; i < next.numPages; i++) {
            memory.setPageMapping(i, next.workingSetPages[i]);
        }

        System.out.println("[OS] Running PID=" + next.processId
            + " (" + next.programName + ")");
    }

    // -------------------------------------------------------
    // Save the current process's CPU state back to its PCB
    // (but DO NOT count a context switch - the process is still running)
    // -------------------------------------------------------
    private void saveCpuToPcb(PCB pcb) {
        cpu.saveState(pcb);
    }

    // -------------------------------------------------------
    // Save the current process's CPU state AND count a real
    // context switch (the process is being switched out)
    // -------------------------------------------------------
    private void saveCurrentProcess(PCB pcb) {
        cpu.saveState(pcb);
        pcb.contextSwitches++;
    }

    // -------------------------------------------------------
    // Free all pages belonging to a process
    // (shared pages are not freed - MemoryManager guards that)
    // -------------------------------------------------------
    private void freePages(PCB pcb) {
        for (int i = 0; i < pcb.numPages; i++) {
            if (pcb.workingSetPages[i] != -1) {
                memory.freePage(pcb.workingSetPages[i]);
                pcb.workingSetPages[i] = -1;
            }
        }
    }

    // -------------------------------------------------------
    // Module 4: release all locks held by a process when it exits
    // -------------------------------------------------------
    private void releaseAllLocksFor(PCB pcb) {
        for (int i = 0; i < NUM_LOCKS; i++) {
            if (lockOwner[i] == pcb.processId) {
                lockOwner[i] = -1;
                System.out.println("[OS] Lock " + (i + 1) + " released by PID="
                    + pcb.processId + " (process exit)");
                // wake any process waiting on this lock
                wakeWaitersForLock(i + 1);
            }
        }
        // restore original priority if it was bumped
        if (pcb.priority != pcb.originalPriority) {
            pcb.priority = pcb.originalPriority;
        }
    }

    // -------------------------------------------------------
    // Helper: find a PCB by its processId, returns null if not found
    // -------------------------------------------------------
    private PCB findPCBById(int pid) {
        for (int i = 0; i < processes.size(); i++) {
            PCB p = processes.get(i);
            if (p.processId == pid) return p;
        }
        return null;
    }

    // -------------------------------------------------------
    // Module 4: try to acquire a lock for a process
    // returns true if acquired, false if process must wait
    // lockNumber is 1-based (spec: lock #1 through #10)
    // -------------------------------------------------------
    private boolean tryAcquireLock(PCB pcb, int lockNumber) {
        // validate
        if (lockNumber < 1 || lockNumber > NUM_LOCKS) {
            System.out.println("[OS] PID=" + pcb.processId
                + " AcquireLock: invalid lock " + lockNumber + " (no-op)");
            return true; // no-op, process continues
        }

        int idx = lockNumber - 1; // 0-based index
        if (lockOwner[idx] == -1) {
            // lock is free - acquire it
            lockOwner[idx] = pcb.processId;
            System.out.println("[OS] PID=" + pcb.processId
                + " acquired lock " + lockNumber);
            return true;
        } else if (lockOwner[idx] == pcb.processId) {
            // same process already owns it - self-deadlock, treat as no-op
            System.out.println("[OS] PID=" + pcb.processId
                + " AcquireLock " + lockNumber + ": already held (no-op)");
            return true;
        } else {
            // lock is held by another process - block
            System.out.println("[OS] PID=" + pcb.processId
                + " waiting for lock " + lockNumber
                + " (held by PID=" + lockOwner[idx] + ")");

            // --- Module 4 fix: priority inheritance ---
            // If we (the waiter) have higher priority than the lock owner,
            // bump the owner's priority up to ours so it can finish faster.
            PCB owner = findPCBById(lockOwner[idx]);
            if (owner != null && pcb.priority > owner.priority) {
                System.out.println("[OS] Priority inheritance: PID=" + owner.processId
                    + " priority " + owner.priority + " -> " + pcb.priority);
                owner.priority = pcb.priority;
            }
            return false;
        }
    }

    // -------------------------------------------------------
    // Module 4: release a lock held by a process
    // -------------------------------------------------------
    private void doReleaseLock(PCB pcb, int lockNumber) {
        if (lockNumber < 1 || lockNumber > NUM_LOCKS) {
            System.out.println("[OS] PID=" + pcb.processId
                + " ReleaseLock: invalid lock " + lockNumber + " (no-op)");
            return;
        }
        int idx = lockNumber - 1;
        if (lockOwner[idx] != pcb.processId) {
            // not held by this process - no-op
            System.out.println("[OS] PID=" + pcb.processId
                + " ReleaseLock " + lockNumber + ": not owner (no-op)");
            return;
        }
        lockOwner[idx] = -1;
        System.out.println("[OS] PID=" + pcb.processId
            + " released lock " + lockNumber);

        // --- Module 4 fix: restore original priority ---
        // If our priority was bumped by inheritance, restore it now.
        if (pcb.priority != pcb.originalPriority) {
            System.out.println("[OS] Priority restored: PID=" + pcb.processId
                + " priority " + pcb.priority + " -> " + pcb.originalPriority);
            pcb.priority = pcb.originalPriority;
        }

        // wake one waiting process (highest priority)
        wakeWaitersForLock(lockNumber);
    }

    // Wake the highest-priority process waiting on a lock and give it the lock
    private void wakeWaitersForLock(int lockNumber) {
        int idx = lockNumber - 1;
        PCB best = null;
        for (int i = 0; i < processes.size(); i++) {
            PCB p = processes.get(i);
            if (p.state == PCB.STATE_WAITING_LOCK && p.waitingOnLock == lockNumber) {
                if (best == null || p.priority > best.priority) {
                    best = p;
                }
            }
        }
        if (best != null) {
            lockOwner[idx] = best.processId;
            best.waitingOnLock = -1;
            best.state = PCB.STATE_READY;
            System.out.println("[OS] PID=" + best.processId
                + " woke up and acquired lock " + lockNumber);
        }
    }

    // -------------------------------------------------------
    // Module 4: signal an event
    // eventNumber is 1-based (1 through 10)
    // -------------------------------------------------------
    private void doSignalEvent(PCB pcb, int eventNumber) {
        if (eventNumber < 1 || eventNumber > NUM_EVENTS) {
            System.out.println("[OS] PID=" + pcb.processId
                + " SignalEvent: invalid event " + eventNumber + " (no-op)");
            return;
        }
        int idx = eventNumber - 1;

        // Look for a waiter to wake (highest priority first, per spec analogy with locks)
        PCB best = null;
        for (int i = 0; i < processes.size(); i++) {
            PCB p = processes.get(i);
            if (p.state == PCB.STATE_WAITING_EVENT && p.waitingOnEvent == eventNumber) {
                if (best == null || p.priority > best.priority) {
                    best = p;
                }
            }
        }

        System.out.println("[OS] PID=" + pcb.processId
            + " signaled event " + eventNumber);

        if (best != null) {
            // wake one waiter; event becomes NonSignaled per spec
            best.waitingOnEvent = -1;
            best.state = PCB.STATE_READY;
            eventSignaled[idx] = false;
            System.out.println("[OS] PID=" + best.processId
                + " woke up on event " + eventNumber);
        } else {
            // No one waiting - leave the event Signaled. The next WaitEvent
            // will consume it (per spec: "any process waiting on it is
            // eligible to run now").
            eventSignaled[idx] = true;
        }
    }

    // -------------------------------------------------------
    // Module 4: process waits on an event
    // returns true if process must block, false if event already signaled
    // -------------------------------------------------------
    private boolean doWaitEvent(PCB pcb, int eventNumber) {
        if (eventNumber < 1 || eventNumber > NUM_EVENTS) {
            System.out.println("[OS] PID=" + pcb.processId
                + " WaitEvent: invalid event " + eventNumber + " (no-op)");
            return false; // continue
        }
        int idx = eventNumber - 1;
        if (eventSignaled[idx]) {
            // already signaled - consume it and continue
            eventSignaled[idx] = false;
            System.out.println("[OS] PID=" + pcb.processId
                + " WaitEvent " + eventNumber + ": already signaled, continuing");
            return false;
        }
        // must wait
        System.out.println("[OS] PID=" + pcb.processId
            + " waiting for event " + eventNumber);
        return true;
    }

    // -------------------------------------------------------
    // Module 5: allocate memory on the heap
    // size      = number of bytes requested
    // resultReg = register that receives the address (or 0 on failure)
    // -------------------------------------------------------
    private void doAlloc(PCB pcb, int size, int resultReg) {
        // Spec: must be inside the heap, must size appropriately, must fail if no contiguous gap.
        if (size <= 0) {
            pcb.registers[resultReg] = 0;
            System.out.println("[OS] PID=" + pcb.processId
                + " Alloc: invalid size " + size + " (returned 0)");
            return;
        }

        // Heap range: from startOfHeap to startOfHeap+HEAP_SIZE (exclusive)
        int heapBegin = pcb.startOfHeap;
        int heapLimit = pcb.startOfHeap + HEAP_SIZE;

        // Sort the existing chunks by start address (simple bubble sort)
        ArrayList<HeapChunk> chunks = pcb.heapChunks;
        for (int i = 0; i < chunks.size(); i++) {
            for (int j = i + 1; j < chunks.size(); j++) {
                if (chunks.get(i).startAddress > chunks.get(j).startAddress) {
                    HeapChunk tmp = chunks.get(i);
                    chunks.set(i, chunks.get(j));
                    chunks.set(j, tmp);
                }
            }
        }

        // Walk through the heap looking for a gap big enough
        int cursor = heapBegin;
        for (int i = 0; i < chunks.size(); i++) {
            HeapChunk c = chunks.get(i);
            int gap = c.startAddress - cursor;
            if (gap >= size) {
                // fits in this gap before chunk c
                HeapChunk nc = new HeapChunk(cursor, size);
                chunks.add(nc);
                pcb.registers[resultReg] = cursor;
                if (cursor + size > pcb.endOfHeap) pcb.endOfHeap = cursor + size;
                System.out.println("[OS] PID=" + pcb.processId
                    + " Alloc " + size + " bytes -> address " + cursor);
                return;
            }
            cursor = c.startAddress + c.size;
        }

        // Try at the end (after the last chunk)
        if (heapLimit - cursor >= size) {
            HeapChunk nc = new HeapChunk(cursor, size);
            chunks.add(nc);
            pcb.registers[resultReg] = cursor;
            if (cursor + size > pcb.endOfHeap) pcb.endOfHeap = cursor + size;
            System.out.println("[OS] PID=" + pcb.processId
                + " Alloc " + size + " bytes -> address " + cursor);
            return;
        }

        // No space - per spec, return 0 in ry
        pcb.registers[resultReg] = 0;
        System.out.println("[OS] PID=" + pcb.processId
            + " Alloc " + size + " bytes FAILED (no space, returned 0)");
    }

    // -------------------------------------------------------
    // Module 5: free a heap chunk by its start address
    // -------------------------------------------------------
    private void doFree(PCB pcb, int address) {
        for (int i = 0; i < pcb.heapChunks.size(); i++) {
            HeapChunk c = pcb.heapChunks.get(i);
            if (c.startAddress == address) {
                pcb.heapChunks.remove(i);
                System.out.println("[OS] PID=" + pcb.processId
                    + " FreeMemory at " + address
                    + " (" + c.size + " bytes)");
                return;
            }
        }
        // Not found - just print and continue
        System.out.println("[OS] PID=" + pcb.processId
            + " FreeMemory at " + address + ": not found (no-op)");
    }

    // -------------------------------------------------------
    // Process control: TerminateProcess
    // The CALLING process keeps running. The TARGET process gets terminated:
    //   - all its pages freed
    //   - all its locks released (and waiters woken)
    //   - its state set to TERMINATED
    // Returns true if the TERMINATOR itself was the target (so the run loop
    // can exit the inner quantum loop).
    // -------------------------------------------------------
    private boolean doTerminate(PCB caller, int targetPid) {
        // self-terminate is treated like exit
        boolean selfKill = (caller.processId == targetPid);

        PCB target = findPCBById(targetPid);
        if (target == null) {
            System.out.println("[OS] PID=" + caller.processId
                + " TerminateProcess: pid " + targetPid + " not found (no-op)");
            return false;
        }
        if (target.state == PCB.STATE_TERMINATED) {
            System.out.println("[OS] PID=" + caller.processId
                + " TerminateProcess: pid " + targetPid + " already terminated");
            return false;
        }
        if (target.isIdle) {
            System.out.println("[OS] PID=" + caller.processId
                + " TerminateProcess: cannot terminate the idle process");
            return false;
        }

        // Free target's pages, release its locks, mark it terminated.
        releaseAllLocksFor(target);
        target.state = PCB.STATE_TERMINATED;
        freePages(target);
        System.out.println("[OS] PID=" + targetPid + " terminated by PID=" + caller.processId
            + "  cycles=" + target.clockCycles
            + "  switches=" + target.contextSwitches
            + "  pageFaults=" + target.pageFaults);
        return selfKill;
    }

    // -------------------------------------------------------
    // Module 4: map shared memory for a process
    // -------------------------------------------------------
    private void doMapSharedMem(PCB pcb, int regionIndex, int resultReg) {
        // Each shared region can be more than one page (1000 bytes per spec).
        // We append all of them after the process's existing pages.
        int pagesEach = memory.getSharedRegionPagesEach();
        int virtualPage = pcb.numPages; // first new virtual page

        // grow the workingSetPages array by pagesEach
        int[] newWS = new int[pcb.numPages + pagesEach];
        for (int i = 0; i < pcb.numPages; i++) {
            newWS[i] = pcb.workingSetPages[i];
        }
        pcb.workingSetPages = newWS;
        pcb.numPages += pagesEach;

        int virtualAddr = memory.mapSharedRegion(regionIndex, virtualPage);
        if (virtualAddr == -1) {
            // failed: write 0, undo the array grow
            pcb.numPages -= pagesEach;
            int[] backWS = new int[pcb.numPages];
            for (int i = 0; i < pcb.numPages; i++) backWS[i] = pcb.workingSetPages[i];
            pcb.workingSetPages = backWS;
            pcb.registers[resultReg] = 0;
            System.out.println("[OS] PID=" + pcb.processId
                + " MapSharedMem region " + regionIndex + " FAILED");
        } else {
            // Store the actual physical pages in workingSetPages so a context switch
            // can re-install the mapping. MemoryManager.freePage protects shared
            // pages, so they won't be released when the process exits.
            int[] physPages = memory.getSharedPhysicalPages(regionIndex);
            for (int j = 0; j < pagesEach; j++) {
                pcb.workingSetPages[virtualPage + j] = physPages[j];
            }

            pcb.registers[resultReg] = virtualAddr;
            System.out.println("[OS] PID=" + pcb.processId
                + " mapped shared region " + regionIndex
                + " (" + pagesEach + " pages) to virtual addr " + virtualAddr);
        }
    }

    // -------------------------------------------------------
    // Decrement sleep counters and wake processes
    // -------------------------------------------------------
    private void tickSleep(int cycles) {
        for (int i = 0; i < processes.size(); i++) {
            PCB pcb = processes.get(i);
            if (pcb.state == PCB.STATE_WAITING_SLEEP) {
                pcb.sleepCounter = pcb.sleepCounter - cycles;
                if (pcb.sleepCounter <= 0) {
                    pcb.sleepCounter = 0;
                    pcb.state = PCB.STATE_READY;
                    System.out.println("[OS] PID=" + pcb.processId + " woke up");
                }
            }
        }
    }

    // -------------------------------------------------------
    // Check if any non-idle process is still alive.
    // (The idle process never exits, so we stop when all
    //  user processes have terminated.)
    // -------------------------------------------------------
    private boolean anyAlive() {
        for (int i = 0; i < processes.size(); i++) {
            PCB pcb = processes.get(i);
            if (pcb.isIdle) continue;
            if (pcb.state != PCB.STATE_TERMINATED) {
                return true;
            }
        }
        return false;
    }

    // -------------------------------------------------------
    // Main scheduler loop
    // -------------------------------------------------------
    public void run() {
        System.out.println("\n=== OS Scheduler Started ===");

        while (anyAlive()) {

            PCB current = pickNextProcess();

            if (current == null) {
                systemClock++;
                tickSleep(1);
                continue;
            }

            switchTo(current);

            int  cyclesRan = 0;
            boolean done   = false;

            while (cyclesRan < current.timeQuantum) {

                boolean keepGoing = true;
                try {
                    keepGoing = cpu.executeOne();
                } catch (RuntimeException ex) {
                    // Module 3 spec: print register values, terminate the process,
                    // schedule another one.
                    System.out.println("[OS] PID=" + current.processId
                        + " ERROR: " + ex.getMessage());
                    System.out.println("Registers at time of error:");
                    for (int r = 1; r <= 14; r++) {
                        System.out.println("  r" + r + " = " + cpu.getRegister(r));
                    }
                    System.out.println("  signFlag = " + cpu.getSignFlag());
                    System.out.println("  zeroFlag = " + cpu.getZeroFlag());

                    saveCurrentProcess(current);
                    releaseAllLocksFor(current);
                    current.state = PCB.STATE_TERMINATED;
                    freePages(current);
                    System.out.println("[OS] PID=" + current.processId + " terminated"
                        + "  cycles=" + current.clockCycles
                        + "  switches=" + current.contextSwitches
                        + "  pageFaults=" + current.pageFaults);
                    done = true;
                    break;
                }
                cyclesRan++;
                current.clockCycles++;
                systemClock++;

                // --- SLEEP ---
                if (cpu.isSleeping()) {
                    saveCurrentProcess(current);
                    current.sleepCounter = cpu.getSleepAmount();
                    current.state = PCB.STATE_WAITING_SLEEP;
                    cpu.setSleeping(false);
                    System.out.println("[OS] PID=" + current.processId
                        + " sleeping for " + current.sleepCounter + " cycles");
                    done = true;
                    break;
                }

                // --- INPUT ---
                if (cpu.isWaitingForInput()) {
                    saveCurrentProcess(current);
                    current.state = PCB.STATE_READY;
                    cpu.setWaitingForInput(false);
                    System.out.print("[OS] Input for PID=" + current.processId + ": ");
                    int inputVal = 0;
                    if (scanner.hasNextInt()) {
                        inputVal = scanner.nextInt();
                    }
                    int instrAddr = current.registers[CPU.IP] - 12;
                    int targetReg = memory.readInt(instrAddr + 4);
                    current.registers[targetReg] = inputVal;
                    done = true;
                    break;
                }

                // --- Module 4: MAP SHARED MEMORY ---
                if (cpu.isMappingSharedMem()) {
                    cpu.setMappingSharedMem(false);
                    int region    = cpu.getSharedMemRegion();
                    int resultReg = cpu.getSharedMemResultReg();
                    // save state so we can write to pcb.registers
                    // (no context switch - process keeps running this quantum)
                    saveCpuToPcb(current);
                    doMapSharedMem(current, region, resultReg);
                    // restore the updated registers back to cpu and keep running
                    cpu.restoreState(current);
                    // do not break - keep running in this quantum
                    continue;
                }

                // --- Module 4: ACQUIRE LOCK ---
                if (cpu.isWaitingForLock()) {
                    int lockNum = cpu.getLockWaitNumber();
                    cpu.setWaitingForLock(false);
                    // first, check if we'd get the lock without committing a context switch
                    saveCpuToPcb(current);
                    boolean acquired = tryAcquireLock(current, lockNum);
                    if (!acquired) {
                        // we are blocked - this IS a real context switch
                        current.contextSwitches++;
                        current.state        = PCB.STATE_WAITING_LOCK;
                        current.waitingOnLock = lockNum;
                        done = true;
                        break;
                    }
                    // acquired - restore and keep running
                    cpu.restoreState(current);
                    continue;
                }

                // --- Module 4: RELEASE LOCK ---
                if (cpu.isReleasingLock()) {
                    int lockNum = cpu.getReleaseLockNumber();
                    cpu.setReleasingLock(false);
                    saveCpuToPcb(current);
                    doReleaseLock(current, lockNum);

                    // Spec: "The process releasing the lock might be swapped out
                    // because an eligible process may have a higher priority than
                    // the one releasing the lock."  Check if a now-ready process
                    // has higher priority and yield to it if so.
                    PCB highest = null;
                    for (int i = 0; i < processes.size(); i++) {
                        PCB p = processes.get(i);
                        if (p == current) continue;
                        if (p.state == PCB.STATE_READY) {
                            if (highest == null || p.priority > highest.priority) {
                                highest = p;
                            }
                        }
                    }
                    if (highest != null && highest.priority > current.priority) {
                        // a higher-priority process is ready - yield
                        current.contextSwitches++;
                        current.state = PCB.STATE_READY;
                        System.out.println("[OS] PID=" + current.processId
                            + " yields after lock release (higher-priority PID="
                            + highest.processId + " ready)");
                        done = true;
                        break;
                    }
                    // no higher-priority process - keep running
                    cpu.restoreState(current);
                    continue;
                }

                // --- Module 4: SIGNAL EVENT ---
                if (cpu.isSignalingEvent()) {
                    int evtNum = cpu.getSignalEventNumber();
                    cpu.setSignalingEvent(false);
                    saveCpuToPcb(current);
                    doSignalEvent(current, evtNum);
                    cpu.restoreState(current);
                    continue;
                }

                // --- Module 4: WAIT EVENT ---
                if (cpu.isWaitingForEvent()) {
                    int evtNum = cpu.getEventWaitNumber();
                    cpu.setWaitingForEvent(false);
                    saveCpuToPcb(current);
                    boolean mustWait = doWaitEvent(current, evtNum);
                    if (mustWait) {
                        // we are blocked - this IS a real context switch
                        current.contextSwitches++;
                        current.state         = PCB.STATE_WAITING_EVENT;
                        current.waitingOnEvent = evtNum;
                        done = true;
                        break;
                    }
                    // event already signaled - restore and keep running
                    cpu.restoreState(current);
                    continue;
                }

                // --- Module 5: ALLOC ---
                if (cpu.isAllocating()) {
                    int size      = cpu.getAllocSize();
                    int resultReg = cpu.getAllocResultReg();
                    cpu.setAllocating(false);
                    saveCpuToPcb(current);
                    doAlloc(current, size, resultReg);
                    cpu.restoreState(current);
                    continue;
                }

                // --- Module 5: FREE MEMORY ---
                if (cpu.isFreeing()) {
                    int addr = cpu.getFreeAddress();
                    cpu.setFreeing(false);
                    saveCpuToPcb(current);
                    doFree(current, addr);
                    cpu.restoreState(current);
                    continue;
                }

                // --- TERMINATE PROCESS ---
                if (cpu.isTerminating()) {
                    int targetPid = cpu.getTerminateTargetPid();
                    cpu.setTerminating(false);
                    saveCpuToPcb(current);
                    boolean selfKill = doTerminate(current, targetPid);
                    if (selfKill) {
                        // we killed ourselves - leave the inner loop
                        done = true;
                        break;
                    }
                    cpu.restoreState(current);
                    continue;
                }

                // --- Module 1: SET PRIORITY ---
                if (cpu.isSettingPriority()) {
                    int newPrio = cpu.getNewPriorityValue();
                    cpu.setSettingPriority(false);
                    // clamp to 1..32 per spec
                    if (newPrio < 1)  newPrio = 1;
                    if (newPrio > 32) newPrio = 32;
                    // idle process always keeps lowest priority
                    if (!current.isIdle) {
                        current.priority         = newPrio;
                        current.originalPriority = newPrio;
                        System.out.println("[OS] PID=" + current.processId
                            + " priority set to " + newPrio);
                    }
                    saveCpuToPcb(current);
                    cpu.restoreState(current);
                    continue;
                }

                // --- EXIT ---
                if (!keepGoing) {
                    saveCurrentProcess(current);
                    // release all locks held by this process
                    releaseAllLocksFor(current);
                    current.state = PCB.STATE_TERMINATED;
                    freePages(current);
                    System.out.println("[OS] PID=" + current.processId + " terminated"
                        + "  cycles=" + current.clockCycles
                        + "  switches=" + current.contextSwitches
                        + "  pageFaults=" + current.pageFaults);
                    done = true;
                    break;
                }
            }

            // quantum expired
            if (!done) {
                saveCurrentProcess(current);
                current.state = PCB.STATE_READY;
                System.out.println("[OS] PID=" + current.processId
                    + " quantum expired after " + cyclesRan + " cycles");
            }

            tickSleep(cyclesRan);
        }

        printStats();
    }

    // -------------------------------------------------------
    // Print final statistics
    // -------------------------------------------------------
    public void printStats() {
        System.out.println("\n=== Statistics ===");
        System.out.println("Total system clock cycles: " + systemClock);
        System.out.println();
        for (int i = 0; i < processes.size(); i++) {
            PCB pcb = processes.get(i);
            System.out.println("PID=" + pcb.processId + " (" + pcb.programName + ")");
            System.out.println("  State:            " + pcb.getStateName());
            System.out.println("  Priority:         " + pcb.priority);
            System.out.println("  Time Quantum:     " + pcb.timeQuantum);
            System.out.println("  Clock Cycles:     " + pcb.clockCycles);
            System.out.println("  Context Switches: " + pcb.contextSwitches);
            System.out.println("  Page Faults:      " + pcb.pageFaults);
            System.out.println();
        }
    }

    // -------------------------------------------------------
    // main
    // Usage (per spec): OS <virtualMemorySize> <pageSize> <prog1.txt> <prog2.txt> ...
    // -------------------------------------------------------
    public static void main(String[] args) {
        if (args.length < 3) {
            System.out.println("Usage: java OperatingSystem <virtualMemorySize> <pageSize> <prog1.txt> [prog2.txt] ...");
            return;
        }

        // first arg is virtual memory size, second is page size (per Module 2 spec)
        int vmSize   = Integer.parseInt(args[0]);
        int pageSize = Integer.parseInt(args[1]);

        // page size must be a power of 2 (Module 2)
        if (pageSize <= 0 || (pageSize & (pageSize - 1)) != 0) {
            System.out.println("Error: page size must be a positive power of 2 (got " + pageSize + ")");
            return;
        }

        OperatingSystem os = new OperatingSystem(vmSize, pageSize);

        // spec: idle process always has lowest priority and quantum of 5
        os.createProcess("test2.txt", 0, 5);
        // tag the just-created process as idle (it was the latest one added)
        if (os.processes.size() > 0) {
            PCB idle = os.processes.get(os.processes.size() - 1);
            idle.isIdle = true;
            os.idle = idle;
        }

        // load the user programs - default priority 16, quantum 10 (per spec)
        for (int i = 2; i < args.length; i++) {
            os.createProcess(args[i], 16, 10);
        }

        os.run();
    }
}