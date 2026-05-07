// Name: Prachi Dhola
//Z-ID: Z2049365

// PhysicalMemory.java

public class PhysicalMemory {
    private byte[] memory;
    private int size;

    public PhysicalMemory(int size) {
        this.size = size;
        this.memory = new byte[size];
    }

    // read one byte from memory
    public byte readByte(int address) {
        if (address < 0 || address >= size) {
            System.out.println("Error: memory address out of bounds: " + address);
            return 0;
        }
        return memory[address];
    }

    // write one byte to memory
    public void writeByte(int address, byte value) {
        if (address < 0 || address >= size) {
            System.out.println("Error: memory address out of bounds: " + address);
            return;
        }
        memory[address] = value;
    }

    // read 4 bytes as an integer (big endian)
    public int readInt(int address) {
        if (address < 0 || address + 3 >= size) {
            System.out.println("Error: memory address out of bounds: " + address);
            return 0;
        }
        
        int value = 0;
        value = value | ((memory[address] & 0xFF) << 24);
        value = value | ((memory[address + 1] & 0xFF) << 16);
        value = value | ((memory[address + 2] & 0xFF) << 8);
        value = value | (memory[address + 3] & 0xFF);
        return value;
    }

    // write 4 bytes from an integer (big endian)
    public void writeInt(int address, int value) {
        if (address < 0 || address + 3 >= size) {
            System.out.println("Error: memory address out of bounds: " + address);
            return;
        }
        
        memory[address] = (byte) ((value >> 24) & 0xFF);
        memory[address + 1] = (byte) ((value >> 16) & 0xFF);
        memory[address + 2] = (byte) ((value >> 8) & 0xFF);
        memory[address + 3] = (byte) (value & 0xFF);
    }

    // write array of bytes to memory
    public void writeBytes(int address, byte[] data) {
        for (int i = 0; i < data.length; i++) {
            memory[address + i] = data[i];
        }
    }

    public int getSize() {
        return size;
    }

    // set all memory to zero
    public void clear() {
        for (int i = 0; i < size; i++) {
            memory[i] = 0;
        }
    }
}