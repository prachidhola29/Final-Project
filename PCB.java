// Name: Prachi Dhola
// Z-ID: Z2049365

// PCB.java - Process Control Block
// Stores all the information about one process

public class PCB {

    // process state values
    public static final int STATE_NEW            = 0;
    public static final int STATE_READY          = 1;
    public static final int STATE_RUNNING        = 2;
    public static final int STATE_WAITING_SLEEP  = 3;
    public static final int STATE_WAITING_LOCK   = 4;
    public static final int STATE_WAITING_EVENT  = 5;
    public static final int STATE_TERMINATED     = 6;

    // --- fields from the spec table ---

    // unique id for this process
    int processId;

    // the length of the code segment
    int codeSize;

    // maximum stack size
    int stackSize;

    // maximum size of the global data section
    int dataSize;

    // address where the heap starts
    int startOfHeap;

    // address where the heap ends
    int endOfHeap;

    // total memory associated with this process
    int processMemorySize;

    // current state of the process
    int state;

    // saved registers (15 slots, index 1-14 used, same as CPU)
    int[] registers;

    // saved sign flag
    boolean signFlag;

    // saved zero flag
    boolean zeroFlag;

    // priority 1 (low) to 32 (high)
    int priority;

    // --- Module 4 fix: priority inheritance ---
    // Saved original priority. When a higher-priority process waits on a lock
    // we hold, the OS bumps our priority. When we release the lock, we
    // restore from this field.
    int originalPriority;

    // how many cycles the process can run before a context switch
    int timeQuantum;

    // total clock cycles this process has run
    long clockCycles;

    // how many more cycles left to sleep
    int sleepCounter;

    // how many times this process has been switched out
    int contextSwitches;

    // Spec: count of page faults this process has incurred (Module 6 will use it).
    // Stays at 0 until Module 6 is added; printed on process exit per spec.
    int pageFaults;

    // working set pages: workingSetPages[virtualPage] = physicalPage
    int[] workingSetPages;

    // number of pages this process has
    int numPages;

    // --- extra fields needed for loading/running ---

    // name of the program file
    String programName;

    // virtual address where code starts (always 0)
    int codeStart;

    // virtual address where global data starts
    int dataStart;

    // virtual address of the top of the stack
    int stackTop;

    // --- Module 4: lock and event waiting ---

    // which lock number this process is waiting to acquire (-1 if not waiting)
    int waitingOnLock;

    // which event number this process is waiting on (-1 if not waiting)
    int waitingOnEvent;

    // --- idle process flag ---
    // true only for the idle process (loaded from idle.txt). Idle has lowest
    // priority, never exits, runs only when no one else is ready.
    boolean isIdle;

    // --- Module 5: heap allocation ---
    // list of currently-allocated heap chunks for this process
    java.util.ArrayList<HeapChunk> heapChunks;

    // constructor
    public PCB(int processId, String programName, int priority, int timeQuantum) {
        this.processId   = processId;
        this.programName = programName;
        this.priority    = priority;
        this.originalPriority = priority;   // saved for priority inheritance
        this.timeQuantum = timeQuantum;

        // start in new state
        this.state = STATE_NEW;

        // zero out counters
        this.clockCycles     = 0;
        this.contextSwitches = 0;
        this.sleepCounter    = 0;
        this.pageFaults      = 0;

        // allocate register storage
        this.registers = new int[15];
        this.signFlag  = false;
        this.zeroFlag  = false;

        // not waiting on anything
        this.waitingOnLock  = -1;
        this.waitingOnEvent = -1;

        // not idle by default
        this.isIdle = false;

        // Module 5: empty heap to start
        this.heapChunks = new java.util.ArrayList<HeapChunk>();
    }

    // return the state as a readable string
    public String getStateName() {
        if (state == STATE_NEW)            return "New";
        if (state == STATE_READY)          return "Ready";
        if (state == STATE_RUNNING)        return "Running";
        if (state == STATE_WAITING_SLEEP)  return "Waiting (Sleep)";
        if (state == STATE_WAITING_LOCK)   return "Waiting (Lock)";
        if (state == STATE_WAITING_EVENT)  return "Waiting (Event)";
        if (state == STATE_TERMINATED)     return "Terminated";
        return "Unknown";
    }
}