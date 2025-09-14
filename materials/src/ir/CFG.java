package ir;

import java.util.*;
import ir.IRFunction;
import ir.operand.IRVariableOperand;
import ir.IRInstruction;

public class CFG {
    private Map<Block, List<Block>> adj = new HashMap();

    public CFG(IRFunction function) {

    }
    // we need to be able to store functions as cfg node and then expand it to join
    // with cfg graph

    public class Block {
        public Set<IRVariableOperand> Gen;
        public Set<IRVariableOperand> Kill;
        public Set<IRVariableOperand> In;
        public Set<IRVariableOperand> Out;
        public Map<Integer, IRInstruction> instructions;
        public int startLine;
        public int endLine;

        public Block() {
            Gen = new HashSet();
            Kill = new HashSet();
            In = new HashSet();
            Out = new HashSet();
            instructions = new HashMap();
        }
    }
}
