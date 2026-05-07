// Name: Prachi Dhola
//Z-ID: Z2049365

// Program.java

import java.io.*;
import java.util.*;

public class Program {
    private byte[] machineCode;
    private int codeSize;
    private String name;

    public Program(String filename) throws IOException {
        this.name = filename;
        loadFile(filename);
    }

    // read the file and convert to machine code
    private void loadFile(String filename) throws IOException {
        ArrayList<byte[]> instructions = new ArrayList<byte[]>();
        
        BufferedReader reader = new BufferedReader(new FileReader(filename));
        String line;
        
        while ((line = reader.readLine()) != null) {
            // remove comments (everything after ;)
            int commentPos = line.indexOf(';');
            if (commentPos != -1) {
                line = line.substring(0, commentPos);
            }
            
            // remove extra spaces
            line = line.trim();
            
            // skip empty lines
            if (line.length() == 0) {
                continue;
            }
            
            // parse this instruction
            byte[] instruction = parseInstruction(line);
            instructions.add(instruction);
        }
        reader.close();
        
        // each instruction is 12 bytes (4 for opcode, 4 for arg1, 4 for arg2)
        codeSize = instructions.size() * 12;
        machineCode = new byte[codeSize];
        
        // copy all instructions into machineCode array
        int pos = 0;
        for (int i = 0; i < instructions.size(); i++) {
            byte[] instr = instructions.get(i);
            for (int j = 0; j < 12; j++) {
                machineCode[pos] = instr[j];
                pos++;
            }
        }
    }

    // parse one line of assembly into 12 bytes
    private byte[] parseInstruction(String line) {
        byte[] instruction = new byte[12];
        
        // split by spaces and commas
        String[] parts = line.split("[\\s,]+");
        
        // get the opcode
        String opcodeName = parts[0].toUpperCase();
        Opcode opcode = Opcode.fromString(opcodeName);
        
        // write opcode as 4 bytes
        int opcodeNum = opcode.getCode();
        instruction[0] = (byte) ((opcodeNum >> 24) & 0xFF);
        instruction[1] = (byte) ((opcodeNum >> 16) & 0xFF);
        instruction[2] = (byte) ((opcodeNum >> 8) & 0xFF);
        instruction[3] = (byte) (opcodeNum & 0xFF);
        
        // parse arguments
        int arg1 = 0;
        int arg2 = 0;
        
        if (parts.length > 1) {
            arg1 = parseArgument(parts[1]);
        }
        if (parts.length > 2) {
            arg2 = parseArgument(parts[2]);
        }
        
        // write arg1 as 4 bytes
        instruction[4] = (byte) ((arg1 >> 24) & 0xFF);
        instruction[5] = (byte) ((arg1 >> 16) & 0xFF);
        instruction[6] = (byte) ((arg1 >> 8) & 0xFF);
        instruction[7] = (byte) (arg1 & 0xFF);
        
        // write arg2 as 4 bytes
        instruction[8] = (byte) ((arg2 >> 24) & 0xFF);
        instruction[9] = (byte) ((arg2 >> 16) & 0xFF);
        instruction[10] = (byte) ((arg2 >> 8) & 0xFF);
        instruction[11] = (byte) (arg2 & 0xFF);
        
        return instruction;
    }

    // parse an argument like r1, #5, @a, or 1234
    private int parseArgument(String arg) {
        arg = arg.trim();
        
        if (arg.length() == 0) {
            return 0;
        }
        
        // register like r1, r2, etc
        if (arg.charAt(0) == 'r' || arg.charAt(0) == 'R') {
            return Integer.parseInt(arg.substring(1));
        }
        
        // number constant like #5
        if (arg.charAt(0) == '#') {
            return Integer.parseInt(arg.substring(1));
        }
        
        // character constant like @a
        if (arg.charAt(0) == '@') {
            return (int) arg.charAt(1);
        }
        
        // plain number (address)
        return Integer.parseInt(arg);
    }

    public byte[] getMachineCode() {
        return machineCode;
    }

    public int getCodeSize() {
        return codeSize;
    }

    public String getName() {
        return name;
    }
}