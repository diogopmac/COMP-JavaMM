package pt.up.fe.comp2026.optimization;

import org.specs.comp.ollir.*;
import org.specs.comp.ollir.inst.*;
import pt.up.fe.comp.jmm.analysis.JmmSemanticsResult;
import pt.up.fe.comp.jmm.ollir.JmmOptimization;
import pt.up.fe.comp.jmm.ollir.OllirResult;
import pt.up.fe.comp2026.CompilerConfig;


import java.util.*;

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
        if (!semanticsResult.config().getOrDefault("optimize", "false").equals("true")) {
            return semanticsResult;
        }

        boolean changed;
        do {
            changed = false;

            var prop = new ConstantPropagationVisitor();
            prop.visit(semanticsResult.getRootNode());
            changed |= prop.changed;

            var fold = new ConstantFoldingVisitor();
            fold.visit(semanticsResult.getRootNode());
            changed |= fold.changed;

        } while (changed);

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

        Map<Instruction, Set<String>> def = new HashMap<>();
        Map<Instruction, Set<String>> use = new HashMap<>();
        Map<Instruction, Set<String>> in = new HashMap<>();
        Map<Instruction, Set<String>> out = new HashMap<>();

        if (reg != -1) {
            var classUnit = ollirResult.getOllirClass();
            classUnit.buildCFGs();

            for (var method : classUnit.getMethods()) {
                for (var inst : method.getInstructions()) {
                    def.put(inst, getDef(inst));
                    use.put(inst, getUse(inst));
                    in.put(inst, new HashSet<>());
                    out.put(inst, new HashSet<>());
                }

                var hasChanges = true;
                while (hasChanges) {
                    hasChanges = false;
                    for (var cur : method.getInstructions()) {
                        var prevIn = new HashSet<>(in.get(cur));
                        var prevOut = new HashSet<>(out.get(cur));

                        var curOut = new HashSet<>(out.get(cur));
                        curOut.removeAll(def.get(cur));
                        var curUse = new HashSet<>(use.get(cur));
                        curUse.addAll(curOut);

                        in.replace(cur, curUse);

                        for (var s : cur.getSuccessorsAsInst()) {
                            out.get(cur).addAll(in.get(s));
                        }

                        if (!prevIn.equals(in.get(cur)) || !prevOut.equals(out.get(cur))) hasChanges = true;
                    }
                }

                var inferenceGraph = buildInferenceGraph(method.getInstructions(), in, out, def);
                var stack = buildColoringStack(reg, inferenceGraph);
                while (stack == null) {
                    stack = buildColoringStack(++reg, inferenceGraph);
                }

                var coloredGraph = buildColoredGraph(stack, inferenceGraph, method);

                var varTable = method.getVarTable();
                for (var v : coloredGraph.keySet()) {
                    varTable.get(v).setVirtualReg(coloredGraph.get(v));
                }
            }
        }


        return ollirResult;
    }

    private Set<String> getDef(Instruction inst) {
        Set<String> defines = new HashSet<>();
        if (inst.getInstType() == InstructionType.ASSIGN) {
            AssignInstruction assignInst = (AssignInstruction) inst;
            var left = assignInst.getDest();

            if (left instanceof Operand op) {
                defines.add(op.getName());
            }
        }
        return defines;
    }

    private Set<String> getUse(Instruction inst) {
        Set<String> uses = new HashSet<>();

        switch (inst.getInstType()) {
            case ASSIGN -> {
                AssignInstruction assignInst = (AssignInstruction) inst;

                var right = assignInst.getRhs();
                var left = assignInst.getDest();

                uses.addAll(getUse(right));

                if (left instanceof ArrayOperand arr) {
                    for (var el : arr.getIndexOperands()) {
                        addElemUse(el, uses);
                    }
                }
            }

            case UNARYOPER -> {
                UnaryOpInstruction unOpInst = (UnaryOpInstruction) inst;

                addElemUse(unOpInst.getOperand(), uses);
            }

            case BINARYOPER -> {
                BinaryOpInstruction binOpInst = (BinaryOpInstruction) inst;

                addElemUse(binOpInst.getLeftOperand(), uses);
                addElemUse(binOpInst.getRightOperand(), uses);
            }

            case CALL -> {
                CallInstruction callInst = (CallInstruction) inst;

                for (var arg : callInst.getArguments()) {
                    addElemUse(arg, uses);
                }
            }

            case BRANCH -> {
                CondBranchInstruction branchInst = (CondBranchInstruction) inst;

                var cond = branchInst.getCondition();
                uses.addAll(getUse(cond));
            }

            case RETURN -> {
                ReturnInstruction retInst = (ReturnInstruction) inst;

                if (retInst.getOperand().isPresent()) {
                    addElemUse(retInst.getOperand().get(), uses);
                }
            }

            case NOPER -> {
                SingleOpInstruction singleOpInst = (SingleOpInstruction) inst;

                addElemUse(singleOpInst.getSingleOperand(), uses);
            }
        }
        return uses;
    }

    private void addElemUse(Element elem, Set<String> uses) {
        if (elem instanceof Operand op) {
            if (!op.isLiteral()) {
                uses.add(op.getName());
            }
        }

        if (elem instanceof ArrayOperand arr) {
            for (var el : arr.getIndexOperands()) {
                addElemUse(el, uses);
            }
        }
    }

    private Map<String, Set<String>> buildInferenceGraph(List<Instruction> instructions, Map<Instruction, Set<String>> in, Map<Instruction, Set<String>> out, Map<Instruction, Set<String>> def) {
        Set<String> variables = new HashSet<>();
        for (var inst : instructions) {
            variables.addAll(in.get(inst));
        }

        Map<String, Set<String>> graph = new HashMap<>();
        for (var v : variables) {
            graph.put(v, new HashSet<>());
        }

        for (var inst : instructions) {

            Set<String> live = new HashSet<>(out.get(inst)); // NOT IN

            Set<String> defs = def.get(inst);

            for (String d : defs) {
                graph.putIfAbsent(d, new HashSet<>());

                for (String l : live) {
                    if (!d.equals(l)) {
                        graph.get(d).add(l);
                        graph.putIfAbsent(l, new HashSet<>());
                        graph.get(l).add(d);
                    }
                }
            }
        }

        return graph;
    }

    Deque<String> buildColoringStack(int k, Map<String, Set<String>> graph) {
        Deque<String> stack = new ArrayDeque<>();
        Map<String, Set<String>> temp = new HashMap<>();
        for (var entry : graph.entrySet()) {
            temp.put(entry.getKey(), new HashSet<>(entry.getValue()));
        }

        while (!temp.isEmpty()) {
            String curNode = null;

            for (var node : temp.keySet()) {
                if (temp.get(node).size() < k) {
                    curNode = node;
                    break;
                }
            }

            if (curNode == null) {
                return null;
            }

            stack.push(curNode);

            for (var neighbor : temp.get(curNode)) {
                temp.get(neighbor).remove(curNode);
            }
            temp.remove(curNode);
        }

        return stack;
    }

    Map<String, Integer> buildColoredGraph(Deque<String> stack, Map<String, Set<String>> graph, Method method) {
        Map<String, Integer> colorGraph = new HashMap<>();

        int reg = method.isStaticMethod() ? 0 : 1;

        for (var param : method.getParams()) {
            Operand op = (Operand) param;
            String name = op.getName();

            colorGraph.put(name, reg);
            reg++;
        }

        while (!stack.isEmpty()) {
            var v = stack.pop();
            if (colorGraph.containsKey(v)) continue;

            Set<Integer> used = new HashSet<>();

            for (var neighbour : graph.get(v)) {
                if (colorGraph.containsKey(neighbour)) {
                    used.add(colorGraph.get(neighbour));
                }
            }

            int color = reg;
            while (used.contains(color)) {
                color++;
            }

            colorGraph.put(v, color);
        }

        return colorGraph;
    }

}
