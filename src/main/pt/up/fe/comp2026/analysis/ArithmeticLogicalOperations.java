package pt.up.fe.comp2026.analysis;

import pt.up.fe.comp.jmm.analysis.table.SymbolTable;
import pt.up.fe.comp.jmm.ast.JmmNode;
import pt.up.fe.comp2026.ast.TypeUtils;
import pt.up.fe.comp2026.jmm.ast.JmmKind;

public class ArithmeticLogicalOperations extends AnalysisVisitor {

    @Override
    public void buildVisitor() {
        addVisit(JmmKind.BINARY_OP, this::visitBinaryOp);
        addVisit(JmmKind.UNARY_OP, this::visitUnaryOp);
        addVisit(JmmKind.NEGATION, this::visitNegation);
    }

    private Void visitBinaryOp(JmmNode operation, SymbolTable table) {
        var leftEntity = TypeUtils.with(table).getExprType(operation.getChild(0));
        var rightEntity = TypeUtils.with(table).getExprType(operation.getChild(1));
        var op = operation.get("op");

        switch(op) {
            case "+", "-", "*", "/", "%" -> {
                if (!leftEntity.equals(TypeUtils.intType()) || !rightEntity.equals(TypeUtils.intType())) {
                    var message = String.format("Operation %s requires integers.", op);
                    addReport(newError(operation, message));
                }
            }
            case ">", "<", ">=", "<=" -> {
                if (!leftEntity.equals(TypeUtils.intType()) || !rightEntity.equals(TypeUtils.intType())) {
                    var message = String.format("Comparison %s requires integers.", op);
                    addReport(newError(operation, message));
                }
            }
            case "==", "!=" -> {
                if (!leftEntity.equals(rightEntity)) {
                    var message = "Operands must have same type.";
                    addReport(newError(operation, message));
                }
            }
            case "&&", "||" -> {
                if (!leftEntity.equals(TypeUtils.booleanType()) || !rightEntity.equals(TypeUtils.booleanType())) {
                    var message = String.format("Logical operation %s requires booleans.", op);
                    addReport(newError(operation, message));
                }
            }

        }
        return null;
    }

    private Void visitUnaryOp(JmmNode operation, SymbolTable table) {
        var entity = TypeUtils.with(table).getExprType(operation.getChildren().getFirst());
        var op = operation.get("op");

        if (!entity.equals(TypeUtils.intType())) {
            var message = String.format("Unary operation %s requires integer.", op);
            addReport(newError(operation, message));
        }

        return null;
    }

    private Void visitNegation(JmmNode negation, SymbolTable table) {

        var exprType = TypeUtils.with(table).getExprType(negation.getChildren().getFirst());

        if(!exprType.equals((TypeUtils.booleanType()))) {
            var message = "Negation '!' requires a boolean expression.";
            addReport(newError(negation, message));
        }

        return null;
    }
}
