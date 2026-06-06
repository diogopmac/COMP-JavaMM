package pt.up.fe.comp2026.backend;

import org.specs.comp.ollir.*;
import org.specs.comp.ollir.inst.*;
import org.specs.comp.ollir.tree.TreeNode;
import org.specs.comp.ollir.type.ArrayType;
import org.specs.comp.ollir.type.BuiltinKind;
import org.specs.comp.ollir.type.BuiltinType;
import org.specs.comp.ollir.type.ClassType;
import org.specs.comp.ollir.type.Type;
import pt.up.fe.comp.jmm.ollir.OllirResult;
import pt.up.fe.comp.jmm.report.Report;
import pt.up.fe.comp2026.optimization.OptUtils;
import pt.up.fe.specs.util.SpecsCheck;
import pt.up.fe.specs.util.classmap.FunctionClassMap;
import pt.up.fe.specs.util.exceptions.NotImplementedException;
import pt.up.fe.specs.util.utilities.StringLines;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Generates Jasmin code from an OllirResult.
 * <p>
 * One JasminGenerator instance per OllirResult.
 */
public class JasminGenerator {

    private static final String NL = "\n";
    private static final String TAB = "   ";
    private static final String SPACE = " ";

    private final OllirResult ollirResult;

    private List<Report> reports;

    private String code;

    private Method currentMethod;

    boolean isInsideAssignment;

    private final JasminUtils types;
    private OptUtils utils;
    private final FunctionClassMap<TreeNode, String> generators;

    private int curStackHeight = 0;
    private int maxStackHeight = 0;

    private void push(int n) {
        curStackHeight += n;
        maxStackHeight = Math.max(maxStackHeight, curStackHeight);
    }

    private void pop(int n) {
        curStackHeight -= n;
    }

    public JasminGenerator(OllirResult ollirResult) {
        this.ollirResult = ollirResult;

        reports = new ArrayList<>();
        code = null;
        currentMethod = null;
        isInsideAssignment = false;

        types = new JasminUtils(ollirResult);
        // Initialize everytime we start a method
        utils = null;
        this.generators = new FunctionClassMap<>();
        generators.put(ClassUnit.class, this::generateClassUnit);
        generators.put(Method.class, this::generateMethod);
        generators.put(AssignInstruction.class, this::generateAssign);
        generators.put(InvokeVirtualInstruction.class, this::generateInvokeVirtual);
        generators.put(InvokeStaticInstruction.class, this::generateInvokeStatic);
        generators.put(InvokeSpecialInstruction.class, this::generateInvokeSpecial);
        generators.put(NewInstruction.class, this::generateNewInstruction);
        generators.put(SingleOpInstruction.class, this::generateSingleOp);
        generators.put(OpCondInstruction.class, this::generateOpCond);
        generators.put(SingleOpCondInstruction.class, this::generateSingleOpCond);
        generators.put(GotoInstruction.class, this::generateGoto);
        generators.put(PutFieldInstruction.class, this::generatePutField);
        generators.put(GetFieldInstruction.class, this::generateGetField);
        generators.put(LiteralElement.class, this::generateLiteral);
        generators.put(Operand.class, this::generateOperand);
        generators.put(BinaryOpInstruction.class, this::generateBinaryOp);
        generators.put(UnaryOpInstruction.class, this::generateUnaryOp);
        generators.put(ReturnInstruction.class, this::generateReturn);
        generators.put(ArrayLengthInstruction.class, this::generateArrayLength);
    }


    private String apply(TreeNode node) {
        var code = new StringBuilder();

        // Print the corresponding OLLIR code as a comment
        //code.append("; ").append(node).append(NL);

        code.append(generators.apply(node));

        return code.toString();
    }

    public List<Report> getReports() {
        return reports;
    }

    public String build() {

        // This way, build is idempotent
        if (code == null) {
            code = apply(ollirResult.getOllirClass());
        }

        return code;
    }


    private String generateClassUnit(ClassUnit classUnit) {

        var code = new StringBuilder();

        // generate class name
        var nameWithPackage = ollirResult.getOllirClass().getClassFullyQualifiedName().replace('.', '/');
        code.append(".class public ").append(nameWithPackage).append(NL).append(NL);

        // TODO: When you support 'extends', this must be updated
        var superClass = ollirResult.getOllirClass().getSuperClass();
        var fullSuperClass = types.getFullClassName(superClass);

        code.append(".super ").append(fullSuperClass).append(NL);

        for (var field : ollirResult.getOllirClass().getFields()) {
            code.append(".field public ").append(types.sanitizeId(field.getFieldName())).append(SPACE);
            code.append(types.getTypeDescriptor(field.getFieldType())).append(NL);
        }

        // generate a single constructor method
        var defaultConstructor = """
                ;default constructor
                .method public <init>()V
                    aload_0
                    invokespecial %s/<init>()V
                    return
                .end method
                """.formatted(fullSuperClass);
        code.append(defaultConstructor);

        // generate code for all other methods
        for (var method : ollirResult.getOllirClass().getMethods()) {

            // Ignore constructor, since there is always one constructor
            // that receives no arguments, and has been already added
            // previously
            if (method.isConstructMethod()) {
                continue;
            }

            code.append(apply(method));
        }

        return code.toString();
    }

    private String generateMethod(Method method) {
        //System.out.println("STARTING METHOD " + method.getMethodName());
        // set method
        currentMethod = method;

        // Initialize utils, to have fresh labels
        utils = new OptUtils(null);
        curStackHeight = 0;
        maxStackHeight = 0;

        var code = new StringBuilder();

        var modifier = types.getModifier(method.getMethodAccessModifier());

        var staticMod = method.isStaticMethod() ? "static " : "";

        var methodName = method.getMethodName();

        var params = method.getParams().stream()
                .map(p -> types.getTypeDescriptor(p.getType()))
                .collect(Collectors.joining());

        var returnType = types.getTypeDescriptor(method.getReturnType());

        code.append("\n.method ").append(modifier)
                .append(staticMod)
                .append(methodName)
                .append("(" + params + ")" + returnType).append(NL);


        var bodyCode = new StringBuilder();
        for (var inst : method.getInstructions()) {
            for (var label : method.getLabels(inst)) {
                bodyCode.append(label).append(":").append(NL);
            }
            var instCode = StringLines.getLines(apply(inst)).stream()
                    .collect(Collectors.joining(NL + TAB, TAB, NL));

            bodyCode.append(instCode);
        }

        int maxReg = -1;
        for (var desc : method.getVarTable().values()) {
            maxReg = Math.max(maxReg, desc.getVirtualReg());
        }

        code.append(TAB).append(".limit stack ").append(maxStackHeight).append(NL);
        code.append(TAB).append(".limit locals ").append(maxReg+1).append(NL);

        code.append(TAB).append(bodyCode);

        code.append(".end method\n");
        //System.out.println("METHOD:\n" + code);
        // unset method
        currentMethod = null;
        //System.out.println("ENDING METHOD " + method.getMethodName());
        return code.toString();
    }

    private String generateAssign(AssignInstruction assign) {

        try {
            isInsideAssignment = true;

            var lhs = assign.getDest();
            var operand = (Operand) lhs;
            var reg = currentMethod.getVarTable().get(operand.getName());

            if(assign.getDest() instanceof ArrayOperand arrayOperand) {
                return generateArrayStore(arrayOperand, assign.getRhs());
            }

            if (reg.getScope() == VarScope.FIELD) {
                var code = new StringBuilder();

                push(1);
                code.append("aload_0").append(NL);
                code.append(apply(assign.getRhs()));
                pop(2);

                var className = ollirResult.getOllirClass().getClassFullyQualifiedName().replace('.', '/');
                var fieldDescriptor = types.getTypeDescriptor(reg.getVarType());

                code.append("putfield ").append(className).append("/").append(operand.getName());
                code.append(" ").append(fieldDescriptor).append(NL);
                return code.toString();
            }

            // Check : x = x +/- constant
            if (assign.getRhs() instanceof BinaryOpInstruction binOp) {
                var op = binOp.getOperation().getOpType();
                if (op == OperationType.ADD || op == OperationType.SUB) {
                    var left = binOp.getLeftOperand();
                    var right = binOp.getRightOperand();

                    // Check x = x + constant
                    if (left instanceof Operand leftOp
                            && leftOp.getName().equals(operand.getName())
                            && right instanceof LiteralElement lit) {
                        int inc = Integer.parseInt(lit.getLiteral());
                        if (op == OperationType.SUB) inc = -inc;
                        if (inc >= -128 && inc <= 127) {
                            return "iinc " + reg.getVirtualReg() + " " + inc + NL;
                        }
                    }

                    // Check x = constant + x
                    if (op == OperationType.ADD
                            && right instanceof Operand rightOp
                            && rightOp.getName().equals(operand.getName())
                            && left instanceof LiteralElement lit) {
                        int inc = Integer.parseInt(lit.getLiteral());
                        if (inc >= -128 && inc <= 127) {
                            return "iinc " + reg.getVirtualReg() + " " + inc + NL;
                        }
                    }
                }
            }

            var code = new StringBuilder();
            code.append(apply(assign.getRhs()));
            pop(1);

            code.append(types.getStore(reg)).append(NL);
            return code.toString();

        } finally {
            isInsideAssignment = false;
        }
    }

    private String generateInvokeVirtual(InvokeVirtualInstruction call){
        var code = new StringBuilder();

        var caller = (Operand) call.getCaller();
        var callerType = types.getFullClassName(((ClassType) caller.getType()).getName());
        var methodName = ((LiteralElement) call.getMethodName()).getLiteral().replace("\"", "");
        var returnStmt = types.getTypeDescriptor(call.getReturnType());

        code.append(apply(call.getCaller()));

        for (var arg : call.getArguments()) code.append(apply(arg));

        var args = call.getArguments().stream()
                .map(arg -> types.getTypeDescriptor(arg.getType()))
                .collect(Collectors.joining());

        code.append("invokevirtual ")
                .append(callerType).append("/")
                .append(methodName).append("(")
                .append(args).append(")")
                .append(returnStmt).append(NL);

        pop(1 + call.getArguments().size());
        if (!(call.getReturnType() instanceof BuiltinType bt && bt.getKind() == BuiltinKind.VOID)) {
            push(1);
            if (!isInsideAssignment) {
                code.append("pop").append(NL);
                pop(1);
            }
        }

        return code.toString();
    }

    private String generateInvokeStatic(InvokeStaticInstruction call){
        var code = new StringBuilder();

        var caller = (Operand) call.getCaller();
        var callerType = types.getFullClassName(((ClassType) caller.getType()).getName());
        var methodName = ((LiteralElement) call.getMethodName()).getLiteral().replace("\"", "");
        var returnStmt = types.getTypeDescriptor(call.getReturnType());

        for (var arg : call.getArguments()) code.append(apply(arg));

        var args = call.getArguments().stream()
                .map(arg -> types.getTypeDescriptor(arg.getType()))
                .collect(Collectors.joining());

        code.append("invokestatic ")
                .append(callerType).append("/")
                .append(methodName).append("(")
                .append(args).append(")")
                .append(returnStmt).append(NL);

        pop(call.getArguments().size());
        if (!(call.getReturnType() instanceof BuiltinType bt && bt.getKind() == BuiltinKind.VOID)) {
            push(1);
            if (!isInsideAssignment) {
                code.append("pop").append(NL);
                pop(1);
            }
        }

        return code.toString();
    }

    private String generateInvokeSpecial(InvokeSpecialInstruction call){
        var code = new StringBuilder();
        var caller = (Operand) call.getCaller();
        var callerType = caller.getName().equals("this")
                ? types.getFullClassName(ollirResult.getOllirClass().getSuperClass())
                : types.getFullClassName(((ClassType) caller.getType()).getName());

        code.append(apply(call.getCaller()));

        for (var arg : call.getArguments()) code.append(apply(arg));

        var args = call.getArguments().stream()
                .map(arg -> types.getTypeDescriptor(arg.getType()))
                .collect(Collectors.joining());

        code.append("invokespecial ").append(callerType).append("/<init>(")
                .append(args).append(")V").append(NL);

        pop(1 + call.getArguments().size());

        return code.toString();
    }

    private String generateNewInstruction(NewInstruction call) {
        var code = new StringBuilder();
        var caller = (Operand) call.getCaller();

        if (caller.getType() instanceof ArrayType) {

            for (var arg : call.getArguments()) {
                code.append(apply(arg));
            }

            int dims = call.getArguments().size();

            if (dims == 1) {
                code.append("newarray int").append(NL);
            } else {
                String desc = getArrayDescriptor(caller.getType());

                code.append("multianewarray ")
                        .append(desc)
                        .append(" ")
                        .append(dims)
                        .append(NL);
            }

            pop(1);
            push(1);
            return code.toString();
        }

        var callerType = types.getFullClassName(((ClassType) caller.getType()).getName());

        code.append("new ").append(callerType).append(NL);
        code.append("dup").append(NL);
        push(2);
        return code.toString();
    }

    private String getArrayDescriptor(Type type) {

        StringBuilder desc = new StringBuilder();

        if (type instanceof ArrayType arrayType) {

            for (int i = 0; i < arrayType.getNumDimensions(); i++) {
                desc.append("[");
            }

            type = arrayType.getElementType();
        }

        if (type instanceof ClassType classType) {
            desc.append("L")
                    .append(types.getFullClassName(classType.getName()))
                    .append(";");
        } else {
            desc.append("I");
        }

        return desc.toString();
    }


    private String generateSingleOp(SingleOpInstruction singleOp) {
        return apply(singleOp.getSingleOperand());
    }

    private String generateSingleOpCond(SingleOpCondInstruction singleOpCond) {
        var code = new StringBuilder();

        code.append(apply(singleOpCond.getCondition().getSingleOperand()));
        code.append("ifne ").append(singleOpCond.getLabel()).append(NL);
        pop(1);

        return code.toString();
    }

    private String generateOpCond(OpCondInstruction opCond) {
        var code = new StringBuilder();

        code.append(apply(opCond.getCondition()));

        code.append("ifne").append(SPACE).append(opCond.getLabel()).append(NL);
        pop(1);

        return code.toString();
    }

    private String generateGoto(GotoInstruction goTo) {
        return "goto " + goTo.getLabel() + NL;
    }

    private String generateGetField(GetFieldInstruction getField) {
        var code = new StringBuilder();

        code.append(apply(getField.getObject()));
        pop(1);

        var className = ollirResult.getOllirClass().getClassFullyQualifiedName().replace('.', '/');
        var fieldName = getField.getField().getName();
        var fieldDescriptor = types.getTypeDescriptor(getField.getFieldType());

        code.append("getfield ").append(className).append("/").append(fieldName)
                .append(SPACE).append(fieldDescriptor).append(NL);
        push(1);

        return code.toString();
    }

    private String generatePutField(PutFieldInstruction putField) {
        var code = new StringBuilder();

        code.append(apply(putField.getObject()));
        code.append(apply(putField.getValue()));
        pop(2);

        var className = ollirResult.getOllirClass().getClassFullyQualifiedName().replace('.', '/');
        var fieldName = putField.getField().getName();
        var fieldDescriptor = types.getTypeDescriptor(putField.getField().getType());

        code.append("putfield ").append(className).append("/").append(fieldName)
                .append(SPACE).append(fieldDescriptor).append(NL);

        return code.toString();
    }

    private String generateLiteral(LiteralElement literal) {
        int value = Integer.parseInt(literal.getLiteral());

        push(1);

        if (value >= 0 && value <= 5) {
            return "iconst_" + value + NL;
        } else if (value >= -128 && value <= 127) {
            return "bipush " + value + NL;
        } else if (value >= -32768 && value <= 32767) {
            return "sipush " + value + NL;
        } else {
            return "ldc " + value + NL;
        }
    }

    private String generateOperand(Operand operand) {
        /*if(operand instanceof ArrayOperand arrayOperand) {
            System.out.println("ARRAY OPERAND");
            System.out.println(arrayOperand);
            System.out.println(arrayOperand.getClass());
        }*/

        if (operand instanceof ArrayOperand arrayOperand) {
            return generateArrayLoad(arrayOperand);
        }

        push(1);

        if (operand.getName().equals("this")) {
            return "aload_0" + NL;
        }
        // get register
        var reg = currentMethod.getVarTable().get(operand.getName());
        if (reg.getScope() == VarScope.FIELD) {
            var className = ollirResult.getOllirClass().getClassFullyQualifiedName().replace('.', '/');
            var fieldDescriptor = types.getTypeDescriptor(reg.getVarType());
            return "aload_0" + NL + "getfield " + className + "/" + operand.getName() + " " + fieldDescriptor + NL;
        }

        return types.getLoad(reg) + NL;
    }


    private String generateBinaryOp(BinaryOpInstruction binaryOp) {

        var code = new StringBuilder();

        var typePrefix = types.getTypePrefix(binaryOp.getOperation().getTypeInfo());

        // apply operation
        var op = switch (binaryOp.getOperation().getOpType()) {
            case ADD -> "add";
            case MUL -> "mul";
            case SUB -> "sub";
            case DIV -> "div";
            case REM -> "rem";
            case LTH, GTH, LTE, GTE, EQ, NEQ -> null;
            default -> throw new NotImplementedException(binaryOp.getOperation().getOpType());
        };

        if (op != null) {
            // load values on the left and on the right
            code.append(apply(binaryOp.getLeftOperand()));
            code.append(apply(binaryOp.getRightOperand()));
            pop(2);

            code.append(typePrefix).append(op).append(NL);
            push(1);
        } else {
            code.append(generateComparison(binaryOp,binaryOp.getLeftOperand(),binaryOp.getRightOperand()));
        }

        return code.toString();
    }

    private String generateComparison(BinaryOpInstruction binaryOp, Element left, Element right) {
        var code = new StringBuilder();

        String trueLabel = utils.nextTemp("if__true");
        String endLabel = utils.nextTemp("if__exit");

        boolean rightIsZero = right instanceof LiteralElement lit && lit.getLiteral().equals("0");
        boolean leftIsZero = left instanceof LiteralElement lit && lit.getLiteral().equals("0");

        var twoOp = switch (binaryOp.getOperation().getOpType()) {
            case LTH -> "if_icmplt";
            case GTH -> "if_icmpgt";
            case LTE -> "if_icmple";
            case GTE -> "if_icmpge";
            case EQ -> "if_icmpeq";
            case NEQ -> "if_icmpne";
            default -> throw new NotImplementedException(binaryOp.getOperation().getOpType());
        };

        var singleOp = switch (binaryOp.getOperation().getOpType()) {
            case LTH -> "iflt";
            case GTH -> "ifgt";
            case LTE -> "ifle";
            case GTE -> "ifge";
            case EQ  -> "ifeq";
            case NEQ -> "ifne";
            default  -> throw new NotImplementedException(binaryOp.getOperation().getOpType());
        };

        // Flipped: when left is zero, 0 < x becomes x > 0
        var flippedOp = switch (binaryOp.getOperation().getOpType()) {
            case LTH -> "ifgt";
            case GTH -> "iflt";
            case LTE -> "ifge";
            case GTE -> "ifle";
            case EQ  -> "ifeq";
            case NEQ -> "ifne";
            default  -> throw new NotImplementedException(binaryOp.getOperation().getOpType());
        };

        if (rightIsZero) {
            code.append(apply(left));
            code.append(singleOp);

            pop(1);
        } else if (leftIsZero) {
            code.append(apply(right));
            code.append(flippedOp);

            pop(1);
        } else {
            code.append(apply(left));
            code.append(apply(right));
            code.append(twoOp);

            pop(2);
        }
        code.append(SPACE).append(trueLabel).append(NL);
        code.append("iconst_0").append(NL);
        code.append("goto ").append(endLabel).append(NL);
        code.append(trueLabel).append(":").append(NL);
        code.append("iconst_1").append(NL);
        code.append(endLabel).append(":").append(NL);

        push(1);

        return code.toString();
    }

    private String generateUnaryOp(UnaryOpInstruction unaryOp) {
        var code = new StringBuilder();

        code.append(apply(unaryOp.getOperand()));
        code.append("iconst_1").append(NL);
        push(1);

        code.append("ixor").append(NL);
        pop(2);
        push(1);

        return code.toString();
    }

    private String generateReturn(ReturnInstruction returnInst) {
        var code = new StringBuilder();

        var returnType = returnInst.getReturnType();

        var typePrefix = types.getTypePrefix(returnType);

        // Load operand into the stack, if present
        returnInst.getOperand().ifPresent(op -> code.append(apply(op)));

        if (returnInst.getOperand().isPresent()) pop(1);

        code.append(typePrefix).append("return").append(NL);

        return code.toString();
    }


    private String generateArrayStore(ArrayOperand dest, Instruction rhs) {
        var code = new StringBuilder();

        var reg = currentMethod.getVarTable().get(dest.getName());

        if (reg.getScope() == VarScope.FIELD) {

            var className = ollirResult.getOllirClass()
                    .getClassFullyQualifiedName()
                    .replace('.', '/');

            code.append("aload_0").append(NL);

            code.append("getfield ")
                    .append(className)
                    .append("/")
                    .append(dest.getName())
                    .append(" ")
                    .append(types.getTypeDescriptor(reg.getVarType()))
                    .append(NL);

        } else {
            code.append(types.getLoad(reg)).append(NL);
        }

        push(1);

        for(var index : dest.getIndexOperands()) {
            code.append(apply(index));
        }

        code.append(apply(rhs));

        if (dest.getType() instanceof ArrayType || dest.getType() instanceof ClassType) {
            code.append("aastore").append(NL);
        } else {
            code.append("iastore").append(NL);
        }
        pop(3);

        return code.toString();
    }

    private String generateArrayLoad(ArrayOperand arrayOperand) {
        var code = new StringBuilder();

        var reg = currentMethod.getVarTable().get(arrayOperand.getName());

        if (reg.getScope() == VarScope.FIELD) {
            var className = ollirResult.getOllirClass().getClassFullyQualifiedName().replace('.', '/');
            code.append("aload_0").append(NL);
            code.append("getfield ").append(className).append("/").append(arrayOperand.getName())
                    .append(" ").append(types.getTypeDescriptor(reg.getVarType())).append(NL);
        } else {
            code.append(types.getLoad(reg)).append(NL);
        }
        push(1);

        for (var index : arrayOperand.getIndexOperands()) {
            code.append(apply(index));
        }
        pop(2);

        if (arrayOperand.getType() instanceof ArrayType || arrayOperand.getType() instanceof ClassType) {
            code.append("aaload").append(NL);
        } else {
            code.append("iaload").append(NL);
        }
        push(1);

        return code.toString();
    }

    private String generateArrayLength(ArrayLengthInstruction inst) {
        var code = new StringBuilder();

        code.append(generators.apply(inst.getCaller()));
        pop(1);

        code.append("arraylength\n");
        push(1);

        return code.toString();
    }
}