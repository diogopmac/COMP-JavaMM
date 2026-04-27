package pt.up.fe.comp2026.optimization;

import org.specs.comp.ollir.Element;
import org.specs.comp.ollir.InstructionType;
import org.specs.comp.ollir.Operand;
import org.specs.comp.ollir.inst.AssignInstruction;
import org.specs.comp.ollir.inst.Instruction;
import pt.up.fe.comp.jmm.analysis.JmmSemanticsResult;
import pt.up.fe.comp.jmm.ollir.JmmOptimization;
import pt.up.fe.comp.jmm.ollir.OllirResult;
import pt.up.fe.comp2026.CompilerConfig;


import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;

public class JmmOptimizationImpl implements JmmOptimization {

    @Override
    public OllirResult toOllir(JmmSemanticsResult semanticsResult) {

        // Create visitor that will generate the OLLIR code
        var visitor = new OllirGeneratorVisitor(semanticsResult.getSymbolTable());

        // Visit the AST and obtain OLLIR code
        var ollirCode = visitor.visit(semanticsResult.getRootNode());

//        System.out.println("\nOLLIR:\n\n" + ollirCode);

        return new OllirResult(semanticsResult, ollirCode, Collections.emptyList());
    }

    @Override
    public JmmSemanticsResult transformAst(JmmSemanticsResult semanticsResult) {

        //TODO: Do your AST-based optimizations here
        return semanticsResult;
    }

    @Override
    public OllirResult transformOllir(OllirResult ollirResult) {

        if (ollirResult.config().getOrDefault("debug", "false").equals("true")) {
            System.out.println("OLLIR CODE:");
            System.out.println(ollirResult.getOllirCode());
        }

        var reg = CompilerConfig.getRegisterAllocation(ollirResult.config());

        HashMap<Instruction, HashSet<String>> def = new HashMap<>();

        if (reg != -1) {
            var classUnit = ollirResult.getOllirClass();
            classUnit.buildCFGs();

            for (var method : classUnit.getMethods()) {
                for (var inst : method.getInstructions()) {
                    HashSet<String> defines = new HashSet<>();

                    if (inst.getInstType() == InstructionType.ASSIGN) {
                        AssignInstruction assignInst = (AssignInstruction) inst;
                        Element left = assignInst.getDest();

                        if (left instanceof Operand op) {
                            defines.add(op.getName());
                        }
                    }

                    def.put(inst, defines);
                }
            }
        }

        return ollirResult;
    }

}
