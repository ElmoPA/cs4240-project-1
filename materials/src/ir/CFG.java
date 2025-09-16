package ir;

import java.util.*;
import ir.IRFunction;
import ir.operand.IRVariableOperand;
import ir.IRInstruction;
import ir.IRInstruction.OpCode;
import ir.operand.IROperand;
import java.io.PrintStream;


public class CFG {
    public Map<Block, List<Block>> predecessors;
    public Map<Block, List<Block>> successors;
    public List<IRInstruction> instructions;
    public Map<String, Integer> labelMap;
    public Set<Integer> leaders;
    public List<Block> blocks;
    public IRPrinter irPrinter = new IRPrinter(new PrintStream(System.out));
    public EnumSet<OpCode> critical_inst = EnumSet.of(
                OpCode.GOTO,
                OpCode.BREQ, OpCode.BRNEQ, OpCode.BRLT, OpCode.BRGT, OpCode.BRGEQ,
                OpCode.RETURN,
                OpCode.CALL, OpCode.CALLR,
                OpCode.ARRAY_STORE,
                OpCode.LABEL);
    public EnumSet<OpCode> assign_inst = EnumSet.of(
                OpCode.ASSIGN,
                OpCode.ADD, OpCode.SUB, OpCode.MULT, OpCode.DIV, OpCode.AND, OpCode.OR,
                OpCode.ARRAY_LOAD);
    public EnumSet<OpCode> branch_inst = EnumSet.of(
                OpCode.BREQ, OpCode.BRNEQ, OpCode.BRLT, OpCode.BRGT, OpCode.BRGEQ);
    Block entry;
    Block end;

    // Constructor for CFG
    public CFG(IRFunction function) {
        instructions = function.instructions;
        labelMap = makeLabelMap(instructions);
        leaders = findLeaders(instructions);
        blocks = makeBlocks(instructions, leaders);
        successors = new HashMap<>();
        predecessors = new HashMap<>();
        connectEdges();
    }

    // Prints the blocks out for debugging
    public void printBlocks() {
        int index = 0;
        for (CFG.Block block: blocks) {
            index++;
            System.out.println("Block " + index + " w/start line @ " + block.startLine + " and end line @ " + block.endLine);
            List<Integer> lines = new ArrayList<>(block.instructions.keySet());
            for (int i = 0; i < lines.size(); i++) {
                int line = lines.get(i);
                irPrinter.printInstruction(block.instructions.get(line));
            }
            System.out.print("Last line: ");
            irPrinter.printInstruction(lastLineFinder(block));
            System.out.println();
        }
    }

    public void printConnections() {
        Map<Block, Integer> correspondingInteger = new HashMap<>();
        for (int k = 0; k < blocks.size(); k++) {
            correspondingInteger.put(blocks.get(k), k);
        }

        for (int i = 0; i < blocks.size(); i++) {
            Block block = blocks.get(i);
            System.out.println("Block " + i + " w/start line @ " + block.startLine + " and end line @ " + block.endLine);
            System.out.println("The following are the successors: ");
            List<Block> allSuccessors = successors.get(block);
            for (int j = 0; j < allSuccessors.size(); j++) {
                Integer successorInteger = correspondingInteger.get(allSuccessors.get(j));
                System.out.println("Block " + successorInteger + " w/start line @ " + allSuccessors.get(j).startLine + " and end line @ " + allSuccessors.get(j).endLine);
            }
            System.out.println("The following are the predecessors: ");
            List<Block> allPredecessors = predecessors.get(block);
            for (int j = 0; j < allPredecessors.size(); j++) {
                Integer predecessorInteger = correspondingInteger.get(allPredecessors.get(j));
                System.out.println("Block " + predecessorInteger +  " w/start line @ " + allPredecessors.get(j).startLine + " and end line @ " + allPredecessors.get(j).endLine);
            }
            System.out.println();
        }
    }

    // Finds the leaders for a function's instructions
    private Set<Integer> findLeaders(List<IRInstruction> instructions) {
        Set<Integer> leaders = new TreeSet<>();
        for (int i = 0; i < instructions.size(); i++) {
            IRInstruction instruction = instructions.get(i);
            //System.out.println("Iteration " + instruction.irLineNumber + ": " + leaders);
            // Add first instruction as a leader
            if (i == 0) {
                //System.out.println("First instruction: " + instruction.irLineNumber);
                leaders.add(instruction.irLineNumber);
            }
            // Add target of goto as a leader
            if (instruction.opCode == OpCode.GOTO) {
                //System.out.println(instruction.operands[0]);
                leaders.add(labelFinder(instructions, instruction.operands[0]));
            }
            // Add target of branch as a leader
            if (branch_inst.contains(instruction.opCode)) {
                //System.out.println("Branch instruction: " + instruction.irLineNumber);
                //System.out.println("Branch target: " + instruction.operands[0]);
                leaders.add(labelFinder(instructions, instruction.operands[0]));
                if (i + 1 < instructions.size()) {
                    leaders.add(instructions.get(i + 1).irLineNumber);
                }
            }
        }
        return leaders;
    }

    // Makes a map of labels to their line numbers
    private Map<String, Integer> makeLabelMap(List<IRInstruction> instructions) {
        Map<String, Integer> labelMap = new HashMap<>();
        for (IRInstruction instruction : instructions) {
            if (instruction.opCode == OpCode.LABEL) {
                labelMap.put(instruction.operands[0].toString(), instruction.irLineNumber);
            }
        }
        return labelMap;
    }

    // Finds which line a label is at
    private int labelFinder(List<IRInstruction> instructions, IROperand label) {
        return labelMap.getOrDefault(label.toString(), -1);
    }

    // Makes the basic blocks for a function's instructions
    private List<Block> makeBlocks(List<IRInstruction> instructions, Set<Integer> leaders) {
        List<Block> blocks = new ArrayList<>();
        List<Integer> leaderList = new ArrayList<>(leaders);
        for (int i = 0; i < leaderList.size(); i++) {
            int startLine = leaderList.get(i);
            int endLine;
            if (i + 1 < leaderList.size()) {
                endLine = leaderList.get(i + 1) - 1;
            } else {
                endLine = instructions.get(instructions.size() - 1).irLineNumber;
            }
            Block block = new Block(startLine, endLine);
            for (IRInstruction instruction : instructions) {
                if (instruction.irLineNumber >= startLine && instruction.irLineNumber <= endLine) {
                    block.instructions.put(instruction.irLineNumber, instruction);
                }
            }
            blocks.add(block);
        }
        return blocks;
    }

    // Make map of blocks and their corresponding first line
    private Map<Integer, Block> makeFirstLineBlockMap(List<Block> blocks) {
        Map<Integer, Block> map = new HashMap<>();
        for (int i = 0; i < blocks.size(); i++) {
            Block block = blocks.get(i);
            map.put(block.startLine, block);
        }
        return map;
    }

    // Adds edges between two block by storing in successor/predecessor maps
    private void addEdge(Block a, Block b) {
        if (!successors.get(a).contains(b)) {
            successors.get(a).add(b);
        }
        if (!predecessors.get(b).contains(a)) {
            predecessors.get(b).add(a);
        }
    }

    // Determines the last IR instruction of the inout block
    private IRInstruction lastLineFinder(Block block) {
        if (block.instructions.isEmpty()) {
            return null;
        }
        List<Integer> lines = new ArrayList<>(block.instructions.keySet());
        int lastLineIndex = lines.get(lines.size() - 1);
        return block.instructions.get(lastLineIndex);
    }

    // Connects the edges between all blocks
    private void connectEdges() {
        Map<Integer, Block> firstLineMap = makeFirstLineBlockMap(blocks);
        for (int i = 0; i < blocks.size(); i++) {
            Block block = blocks.get(i);
            predecessors.putIfAbsent(block, new ArrayList<>());
            successors.putIfAbsent(block, new ArrayList<>());
        }

        for (int i = 0; i < blocks.size(); i++) {
            Block block = blocks.get(i);
            IRInstruction lastInstruction = lastLineFinder(block);
            Block nextBlock1 = null;
            Block nextBlock2 = null;
            if (i + 1 < blocks.size()) {
                nextBlock1 = blocks.get(i + 1);
            }
            if (lastInstruction.opCode == OpCode.GOTO) {
                Integer targetLineNumber = labelMap.get(lastInstruction.operands[0].toString());
                nextBlock2 = firstLineMap.get(targetLineNumber);
                addEdge(block, nextBlock2);
            } else if (branch_inst.contains(lastInstruction.opCode)){
                Integer targetLineNumber = labelMap.get(lastInstruction.operands[0].toString());
                nextBlock2 = firstLineMap.get(targetLineNumber);
                addEdge(block, nextBlock2);
                addEdge(block, nextBlock1);
            } else if (lastInstruction.opCode == OpCode.RETURN) {
                // Do nothing
            } else {
                if (nextBlock1 != null) {
                    addEdge(block, nextBlock1);
                }
            }
        }
    }
    // we need to be able to store functions as cfg node and then expand it to join
    // with cfg graph

    public class Block {
        public Map<IRVariableOperand, IRInstruction> Gen;
        public Map<IRVariableOperand, IRInstruction> Kill;
        public Map<IRVariableOperand, IRInstruction> In;
        public Map<IRVariableOperand, IRInstruction> Out;
        public Map<Integer, IRInstruction> instructions;
        public int startLine;
        public int endLine;
 
        public Block() {
            Gen = new HashMap<>();
            Kill = new HashMap<>();
            In = new HashMap<>();
            Out = new HashMap<>();
            instructions = new LinkedHashMap<>();
        }

        public Block(int startLine, int endLine) {
            this();
            this.startLine = startLine;
            this.endLine = endLine;
        }
    }
}
