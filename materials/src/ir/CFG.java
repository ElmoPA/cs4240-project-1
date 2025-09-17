package ir;

import java.util.*;

import ir.operand.IRVariableOperand;
import ir.IRInstruction.OpCode;
import ir.operand.IROperand;
import java.io.PrintStream;

public class CFG {
    public Map<Block, List<Block>> predecessors;
    public Map<Block, List<Block>> successors;
    public List<IRInstruction> instructions;
    public Map<String, Integer> labelMap;
    public Map<String, Set<IRInstruction>> globalDef;
    public Map<Integer, IRInstruction> globalNumInstMap;
    public Set<Integer> leaders;
    public List<Block> blocks;
    public IRPrinter irPrinter = new IRPrinter(new PrintStream(System.out));
    public EnumSet<OpCode> critical_inst = EnumSet.of(
            OpCode.GOTO,
            OpCode.BREQ, OpCode.BRNEQ, OpCode.BRLT, OpCode.BRGT, OpCode.BRGEQ,
            OpCode.RETURN,
            OpCode.CALL, OpCode.CALLR,
            OpCode.ARRAY_STORE);
    public EnumSet<OpCode> assign_inst = EnumSet.of(
            OpCode.ASSIGN,
            OpCode.ADD, OpCode.SUB, OpCode.MULT, OpCode.DIV, OpCode.AND, OpCode.OR,
            OpCode.ARRAY_LOAD);
    public EnumSet<OpCode> branch_inst = EnumSet.of(
            OpCode.BREQ, OpCode.BRNEQ, OpCode.BRLT, OpCode.BRGT, OpCode.BRGEQ, OpCode.GOTO);
    Block entry;
    Block end;
    public int startLine;

    // Constructor for CFG
    public CFG(IRFunction function) {
        instructions = function.instructions;
        labelMap = makeLabelMap(instructions);
        leaders = findLeaders(instructions);
        blocks = makeBlocks(instructions, leaders);
        successors = new HashMap<>();
        predecessors = new HashMap<>();
        connectEdges();
        startLine = Integer.MAX_VALUE;
        for (IRInstruction inst : function.instructions) {
            startLine = Math.min(inst.irLineNumber, startLine);
        }
    }

    public ArrayList<IRInstruction> markingAlgorithm() {
        Set<IRInstruction> marked = new LinkedHashSet<>();
        ArrayDeque<IRInstruction> worklist = new ArrayDeque<>();

        // Marks the initial critical instruction -- code works
        for (int i = 0; i < blocks.size(); i++) {
            Block block = blocks.get(i);
            List<Integer> lineNumbers = new ArrayList<>(block.instructions.keySet());
            for (int j = 0; j < lineNumbers.size(); j++) {
                int lineNumber = lineNumbers.get(j);
                IRInstruction instruction = block.instructions.get(lineNumber);
                if (critical_inst.contains(instruction.opCode)) {
                    marked.add(instruction);
                    worklist.add(instruction);
                }
            }
        }
        // Goes through worklist and determines which def reaches the operand
        while (!worklist.isEmpty()) {
            IRInstruction popped = worklist.removeFirst();
            // System.out.printf("inst line: %d block end line: %d\n", popped.irLineNumber,
            // whichBlockFinder(popped).endLine);
            Set<IRInstruction> val = findReachDefinitions(whichBlockFinder(popped), popped);
            for (IRInstruction curInst : val) {
                if (!marked.contains(curInst)) {
                    marked.add(curInst);
                    worklist.addLast(curInst);
                }
            }
        }
        ArrayList<IRInstruction> output = cleanup(marked);

        return output;
    }

    // Adds all instructions that are marked to a list
    // Should be the final call that results in the correct output
    public ArrayList<IRInstruction> cleanup(Set<IRInstruction> marked) {
        ArrayList<IRInstruction> postDCEInstructions = new ArrayList<>();
        for (int i = 0; i < instructions.size(); i++) {
            if (marked.contains(instructions.get(i))) {
                postDCEInstructions.add(instructions.get(i));
            }
        }
        return postDCEInstructions;
    }

    // Prints the blocks out for debugging
    public void printBlocks() {
        int index = 0;
        for (CFG.Block block : blocks) {
            index++;
            System.out.println(
                    "Block " + index + " w/start line @ " + block.startLine + " and end line @ " + block.endLine);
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

    // Prints the connections between the blocks
    public void printConnections() {
        Map<Block, Integer> correspondingInteger = new HashMap<>();
        for (int k = 0; k < blocks.size(); k++) {
            correspondingInteger.put(blocks.get(k), k);
        }

        for (int i = 0; i < blocks.size(); i++) {
            System.out.println();
            Block block = blocks.get(i);
            System.out.println("Block " + i + " w/start line @ " + block.startLine + " and end line@ " + block.endLine);
            // System.out.println("The following are the successors: ");
            // List<Block> allSuccessors = successors.get(block);
            // for (int j = 0; j < allSuccessors.size(); j++) {
            // Integer successorInteger = correspondingInteger.get(allSuccessors.get(j));
            // System.out.println("Block " + successorInteger + " w/start line @ " +
            // allSuccessors.get(j).startLine
            // + " and end line @ " + allSuccessors.get(j).endLine);
            // }
            // System.out.println("The following are the predecessors: ");
            // List<Block> allPredecessors = predecessors.get(block);
            // for (int j = 0; j < allPredecessors.size(); j++) {
            // Integer predecessorInteger =
            // correspondingInteger.get(allPredecessors.get(j));
            // System.out.println("Block " + predecessorInteger + " w/start line @ " +
            // allPredecessors.get(j).startLine
            // + " and end line @ " + allPredecessors.get(j).endLine);
            // }
            // System.out.println();
            System.out.print("\nGen set: ");
            for (IRInstruction inst : block.Gen.values()) {
                System.out.printf("%d, ", inst.irLineNumber);
            }
            System.out.print("\nKill set: ");
            for (IRInstruction inst : block.Kill) {
                System.out.printf("%d, ", inst.irLineNumber);
            }
            System.out.print("\nIn set: ");
            for (String var : block.In.keySet()) {
                for (IRInstruction inst : block.In.get(var)) {
                    System.out.printf("%d, ", inst.irLineNumber);
                }
            }
            System.out.print("\nOut set: ");
            for (String var : block.Out.keySet()) {
                for (IRInstruction inst : block.Out.get(var)) {
                    System.out.printf("%d, ", inst.irLineNumber);
                }
            }
            System.out.println();
        }
    }

    // Finds the leaders for a function's instructions
    private Set<Integer> findLeaders(List<IRInstruction> instructions) {
        Set<Integer> leaders = new TreeSet<>();
        for (int i = 0; i < instructions.size(); i++) {
            IRInstruction instruction = instructions.get(i);
            // System.out.println("Iteration " + instruction.irLineNumber + ": " + leaders);
            // Add first instruction as a leader
            if (i == 0) {
                // System.out.println("First instruction: " + instruction.irLineNumber);
                leaders.add(instruction.irLineNumber);
            }
            // Add target of goto as a leader
            if (instruction.opCode == OpCode.GOTO) {
                // System.out.println(instruction.operands[0]);
                leaders.add(labelFinder(instructions, instruction.operands[0]));
            }
            // Add target of branch as a leader
            if (branch_inst.contains(instruction.opCode)) {
                // System.out.println("Branch instruction: " + instruction.irLineNumber);
                // System.out.println("Branch target: " + instruction.operands[0]);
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

    // Finds the block a line belongs to -> need to test if == works
    private Block whichBlockFinder(IRInstruction instruction) {
        for (int i = 0; i < blocks.size(); i++) {
            Block block = blocks.get(i);
            List<Integer> lines = new ArrayList<>(block.instructions.keySet());
            for (int j = 0; j < lines.size(); j++) {
                if (block.instructions.get(lines.get(j)) == instruction) {
                    return block;
                }
            }
        }
        return null;
    }

    private Set<IRInstruction> findReachDefinitions(Block block, IRInstruction inst) {
        Set<IRInstruction> output = new TreeSet<>(Comparator
                .comparingInt((IRInstruction ir) -> ir.irLineNumber)
                .thenComparingInt(System::identityHashCode));
        if (branch_inst.contains(inst.opCode)) {
            output.add(instructions.get(labelFinder(instructions, inst.operands[0]) - startLine));
        }
        for (int j = 1; j < inst.operands.length; j++) {
            boolean found = false;
            for (int i = inst.irLineNumber - 1; i >= block.startLine; i--) {
                IRInstruction curInst = block.instructions.get(i);
                // System.out.printf("%s \n", curInst.irLineNumber);
                if (assign_inst.contains(curInst.opCode)) {
                    if (inst.operands[j] instanceof IRVariableOperand) {
                        IRVariableOperand ori_operand = (IRVariableOperand) inst.operands[j];
                        // operand[0] does not exist for these instructions

                        if (curInst.opCode.equals(OpCode.LABEL) && curInst.opCode.equals(OpCode.CALL)) {
                            continue;
                        }

                        // System.out.printf("%d %s %s\n", curInst.irLineNumber,
                        // curInst.operands[0].toString(),
                        // curInst.operands[0].getClass().getName());
                        if (((IRVariableOperand) curInst.operands[0]).getName().equals(ori_operand.getName())) {
                            output.add(curInst);
                            found = true;
                            break;
                        }
                    }

                }
            }
            if (!found && inst.operands[j] instanceof IRVariableOperand) {
                IRVariableOperand curOperand = (IRVariableOperand) inst.operands[j];
                if (block.In.containsKey(curOperand.getName())) {
                    output.addAll(block.In.get(curOperand.getName()));
                }
            }

        }

        // System.out.printf("\nMarked: ");
        for (IRInstruction instPrint : output) {
            System.out.printf("%d, ", instPrint.irLineNumber);
        }
        System.out.println();
        return output;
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
            } else if (branch_inst.contains(lastInstruction.opCode)) {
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

    public void createReachingDefinitions() {
        globalDef = new HashMap<>();
        globalNumInstMap = new HashMap<>();
        // create Gen Set and Global Def
        for (Block curBlock : successors.keySet()) {
            globalNumInstMap.putAll(curBlock.instructions);
            for (IRInstruction curInst : curBlock.instructions.values()) {
                OpCode curOpcode = curInst.opCode;
                if (assign_inst.contains(curOpcode)) {
                    IRVariableOperand v = (IRVariableOperand) curInst.operands[0];
                    curBlock.Gen.put(v.getName(), curInst);
                    if (globalDef.containsKey(v.getName())) {
                        globalDef.get(v.getName()).add(curInst);
                    } else {
                        Set<IRInstruction> temp = new HashSet<IRInstruction>();
                        globalDef.put(v.getName(), temp);
                        globalDef.get(v.getName()).add(curInst);
                    }
                }
            }
        }

        // for (String var : globalDef.keySet()) {
        // System.out.printf("\n\nCurrent var {%s}: ", var.toString());
        // for (IRInstruction instruction : globalDef.get(var)) {
        // System.out.printf("%s, ", instruction.toString());
        // }
        // }
        // instruction to bitmask index map
        // create the Kill set
        for (Block curBlock : successors.keySet()) {
            for (String operand : curBlock.Gen.keySet()) {
                curBlock.Kill.addAll(globalDef.get(operand));
                // remove if var exist in Gen
                if (curBlock.Gen.containsKey(operand) && curBlock.Kill.contains(curBlock.Gen.get(operand))) {
                    curBlock.Kill.remove(curBlock.Gen.get(operand));
                }
            }
        }

        // Iterating, initializing bitmask for Out
        for (Block curBlock : successors.keySet()) {
            // curBlock.GenMask = new BitSet();
            // curBlock.KillMask = new BitSet();
            // curBlock.InMask = new BitSet();
            // curBlock.OutMask = new BitSet();
            curBlock.GenMask.clear();
            curBlock.KillMask.clear();
            curBlock.InMask.clear();
            curBlock.OutMask.clear();
            for (IRInstruction genInst : curBlock.Gen.values()) {
                curBlock.OutMask.set(genInst.irLineNumber);
                curBlock.GenMask.set(genInst.irLineNumber);
            }
            for (IRInstruction killInst : curBlock.Kill) {
                curBlock.KillMask.set(killInst.irLineNumber);
            }
        }

        boolean change = false;
        do {
            change = false;
            for (Map.Entry<Block, List<Block>> curPair : successors.entrySet()) {
                Block curBlock = curPair.getKey();
                List<Block> nextBlocks = curPair.getValue();
                curBlock.prevInMask = curBlock.InMask;
                curBlock.InMask = new BitSet();
                curBlock.prevOutMask = curBlock.OutMask;
                curBlock.OutMask = new BitSet();
            }
            // update the IN set
            for (Map.Entry<Block, List<Block>> curPair : successors.entrySet()) {
                Block curBlock = curPair.getKey();
                List<Block> nextBlocks = curPair.getValue();
                for (Block nextBlock : nextBlocks) {
                    nextBlock.InMask.or(curBlock.prevOutMask);
                }
            }
            // update the Out set
            for (Map.Entry<Block, List<Block>> curPair : successors.entrySet()) {
                Block curBlock = curPair.getKey();
                List<Block> nextBlocks = curPair.getValue();
                curBlock.OutMask.or(curBlock.InMask);
                curBlock.OutMask.andNot(curBlock.KillMask); // set difference
                curBlock.OutMask.or(curBlock.GenMask);
            }
            for (Map.Entry<Block, List<Block>> curPair : successors.entrySet()) {
                Block curBlock = curPair.getKey();
                List<Block> nextBlocks = curPair.getValue();
                curBlock.prevInMask.xor(curBlock.InMask);
                if (!curBlock.prevInMask.isEmpty()) {
                    change = true;
                }
                curBlock.prevOutMask.xor(curBlock.OutMask);
                if (!curBlock.prevOutMask.isEmpty()) {
                    change = true;
                }
            }

        } while (change);

        for (Block b : successors.keySet()) {
            b.In.clear();
            b.Out.clear();

            for (int i = b.InMask.nextSetBit(0); i >= 0; i = b.InMask.nextSetBit(i + 1)) {
                IRInstruction inst = globalNumInstMap.get(i);
                if (inst != null && assign_inst.contains(inst.opCode)) {
                    IRVariableOperand v = (IRVariableOperand) inst.operands[0];
                    b.In.computeIfAbsent(v.getName(), k -> new ArrayList<>()).add(inst);
                }
                if (i == Integer.MAX_VALUE)
                    break;
            }

            for (int i = b.OutMask.nextSetBit(0); i >= 0; i = b.OutMask.nextSetBit(i + 1)) {
                IRInstruction inst = globalNumInstMap.get(i);
                if (inst != null && assign_inst.contains(inst.opCode)) {
                    IRVariableOperand v = (IRVariableOperand) inst.operands[0];
                    b.Out.computeIfAbsent(v.getName(), k -> new ArrayList<>()).add(inst);
                }
                if (i == Integer.MAX_VALUE)
                    break;
            }
        }

    }
    // we need to be able to store functions as cfg node and then expand it to join
    // with cfg graph

    public class Block {
        public Map<String, IRInstruction> Gen;
        public Set<IRInstruction> Kill;
        public Map<String, List<IRInstruction>> In;
        public Map<String, List<IRInstruction>> Out;
        public Map<Integer, IRInstruction> instructions;
        public int startLine;
        public int endLine;
        public BitSet InMask;
        public BitSet OutMask;
        public BitSet GenMask;
        public BitSet KillMask;
        public BitSet prevInMask;
        public BitSet prevOutMask;

        public Block() {
            Gen = new HashMap();
            Kill = new HashSet();
            In = new HashMap();
            Out = new HashMap();
            instructions = new TreeMap();
            InMask = new BitSet();
            OutMask = new BitSet();
            GenMask = new BitSet();
            KillMask = new BitSet();
        }

        public Block(int startLine, int endLine) {
            this();
            this.startLine = startLine;
            this.endLine = endLine;
        }
    }
}