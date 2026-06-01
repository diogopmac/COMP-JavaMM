package pt.up.fe.comp2026.analysis;

import pt.up.fe.comp.jmm.analysis.table.SymbolTable;
import pt.up.fe.comp.jmm.analysis.table.type.JmmType;
import pt.up.fe.comp.jmm.analysis.table.type.impls.JmmArrayType;
import pt.up.fe.comp.jmm.analysis.table.type.impls.JmmPrimitiveType;
import pt.up.fe.comp.jmm.ast.JmmNode;
import pt.up.fe.comp2026.ast.TypeUtils;
import pt.up.fe.comp2026.jmm.ast.JmmKind;

public class ArraySemanticAnalysis extends AnalysisVisitor {

    @Override
    public void buildVisitor() {
        addVisit(JmmKind.ACCESS_ARRAY, this::visitArrayAccess);
        addVisit(JmmKind.ASSIGN_STMT, this::visitAssign);
        addVisit(JmmKind.LENGTH, this::visitLength);
        addVisit(JmmKind.BINARY_OP, this::visitBinaryOp);
        addVisit(JmmKind.NEW_ARRAY, this::visitNewArray);
        addVisit(JmmKind.NEW_EMPTY_ARRAY_INVALID, this::visitNewEmptyArrayInvalid);
        addVisit(JmmKind.NEW_EMPTY_ARRAY, this::visitNewEmptyArray);
    }

    private Void visitNewEmptyArrayInvalid(JmmNode node, SymbolTable table) {
        addReport(newError(node, "Array must have at least the first dimension specified."));
        return null;
    }

    private Void visitNewEmptyArray(JmmNode node, SymbolTable table) {

        var typeUtils = TypeUtils.with(table);

        for (var sizeExpr : node.getChildren()) {

            try {

                var sizeType = typeUtils.getExprType(sizeExpr);

                if (!sizeType.equals(JmmPrimitiveType.INT)) {

                    addReport(newError(
                            sizeExpr,
                            String.format(
                                    "Array size must be int, but found '%s'.",
                                    sizeType
                            )
                    ));
                }

            } catch (Exception ignored) {}
        }

        return null;
    }

    private Void visitArrayAccess(JmmNode accessArray, SymbolTable table) {
        var typeUtils = TypeUtils.with(table);
        var arrayExpr = accessArray.getChild(0);
        var indexExpr = accessArray.getChild(1);

        try {
            var arrayType = typeUtils.getExprType(arrayExpr);
            if (!arrayType.isArray()) {
                addReport(newError(accessArray, String.format(
                        "Array access over non-array type '%s'.", arrayType.toString()
                )));
                return null;
            }
        } catch (Exception e) {}

        try {
            var indexType = typeUtils.getExprType(indexExpr);
            if (!indexType.equals(JmmPrimitiveType.INT)) {
                addReport(newError(indexExpr, String.format(
                        "Array index must be int, but found '%s'.", indexType.toString()
                )));
            }
        } catch (Exception e) {}

        return null;
    }

    private Void visitLength(JmmNode lengthNode, SymbolTable table) {
        var typeUtils = TypeUtils.with(table);
        var target = lengthNode.getChild(0);

        try {
            var type = typeUtils.getExprType(target);
            if (!type.isArray()) {
                addReport(newError(lengthNode, String.format(
                        "Cannot access '.length' on non-array type '%s'.", type.toString()
                )));
            }
        } catch (Exception e) {}

        return null;
    }

    private Void visitBinaryOp(JmmNode binaryOp, SymbolTable table) {
        var op = binaryOp.get("op");
        if (!op.equals("+") && !op.equals("-") && !op.equals("*") && !op.equals("/") && !op.equals("%")) {
            return null;
        }

        var typeUtils = TypeUtils.with(table);

        for (var child : binaryOp.getChildren()) {
            try {
                var type = typeUtils.getExprType(child);
                if (type.isArray()) {
                    addReport(newError(child, "Arrays cannot be used in arithmetic expressions."));
                }
            } catch (Exception e) {}
        }

        return null;
    }

    private Void visitAssign(JmmNode assignStmt, SymbolTable table) {
        var typeUtils = TypeUtils.with(table);
        var children = assignStmt.getChildren();

        boolean isArrayStore = children.size() > 1;

        if (isArrayStore) {
            visitArrayStore(assignStmt, table, typeUtils, children);
        } else {
            visitSimpleAssign(assignStmt, table, typeUtils, children);
        }

        return null;
    }

    private void visitArrayStore(JmmNode assignStmt, SymbolTable table, TypeUtils typeUtils, java.util.List<JmmNode> children) {
        var valueExpr = children.getLast();
        var indexExprs = children.subList(0, children.size() - 1);

        JmmType varType;
        try {
            varType = typeUtils.getVarType(assignStmt.get("var"), assignStmt);
        } catch (Exception e) {
            return;
        }

        if (!varType.isArray()) {
            addReport(newError(assignStmt, String.format(
                    "Cannot index non-array type '%s'.", varType.toString()
            )));
            return;
        }

        for (var indexExpr : indexExprs) {
            try {
                var indexType = typeUtils.getExprType(indexExpr);
                if (!indexType.equals(JmmPrimitiveType.INT)) {
                    addReport(newError(indexExpr, String.format(
                            "Array index must be int, but found '%s'.", indexType.toString()
                    )));
                    return;
                }
            } catch (Exception e) {}
        }

        try {
            var valueType = typeUtils.getExprType(valueExpr);
            JmmType elementType = varType;

            JmmType currentType = varType;

            for (var indexExpr : indexExprs) {

                if (!currentType.isArray()) {

                    addReport(newError(indexExpr,
                            "Too many dimensions accessed for array."));
                    return;
                }

                currentType = currentType.asArray().itemType();
            }

            for (int i = 0; i < indexExprs.size(); i++) {

                if (!elementType.isArray()) {
                    addReport(newError(assignStmt,
                            "Too many array dimensions accessed."));
                    return;
                }

                elementType = elementType.asArray().itemType();
            }
            if (!valueType.equals(elementType)) {
                addReport(newError(valueExpr, String.format(
                        "Cannot store '%s' in array of '%s'.", valueType.toString(), elementType.toString()
                )));
            }
        } catch (Exception e) {}
    }

    private Void visitNewArray(JmmNode newArray, SymbolTable table) {
        var typeUtils = TypeUtils.with(table);
        var elements = newArray.getChildren();

        for (var element : elements) {
            try {
                var elementType = typeUtils.getExprType(element);
                if (!elementType.equals(JmmPrimitiveType.INT)) {
                    addReport(newError(element, String.format(
                            "Array initializer element must be int, but found '%s'.", elementType.toString()
                    )));
                }
            } catch (Exception e) {}
        }

        return null;
    }

    private void visitSimpleAssign(JmmNode assignStmt, SymbolTable table, TypeUtils typeUtils, java.util.List<JmmNode> children) {
        var valueExpr = children.getFirst();

        JmmType leftType;
        JmmType rightType;

        try {
            leftType = typeUtils.getVarType(assignStmt.get("var"), assignStmt);
            rightType = typeUtils.getExprType(valueExpr);
        } catch (Exception e) {
            return;
        }

        if (JmmKind.NEW_EMPTY_ARRAY_INVALID.check(valueExpr)) {
            return; // erro já reportado no visitNewEmptyArrayInvalid
        }

        if (JmmKind.NEW_EMPTY_ARRAY.check(valueExpr)) {

            if (!leftType.isArray()) {
                addReport(newError(assignStmt,
                        "Cannot assign array to non-array type " + leftType));
                return;
            }

            for (var sizeExpr : valueExpr.getChildren()) {
                var sizeType = typeUtils.getExprType(sizeExpr);

                if (!sizeType.equals(JmmPrimitiveType.INT)) {
                    addReport(newError(sizeExpr,
                            "Array size must be int but found " + sizeType));
                }
            }

            if (leftType.isArray() && rightType.isArray()) {

                var leftDepth = getArrayDepth(leftType);
                var rightDepth = getArrayDepth(rightType);

                if (leftDepth != rightDepth) {
                    addReport(newError(assignStmt,
                            "Cannot assign '" + rightType + "' to '" + leftType + "'"));
                }

                return;
            }
        }

        if (JmmKind.NEW_ARRAY.check(valueExpr)) {
            if (!leftType.isArray()) {
                addReport(newError(assignStmt, String.format(
                        "Cannot assign 'new int[]{}' to non-array type '%s'.", leftType.toString()
                )));
            }
            return;
        }

        if (leftType.isClass() && rightType.isClass()) return;

        if (leftType.isArray() || rightType.isArray()) {
            if (!leftType.equals(rightType)) {
                addReport(newError(assignStmt, String.format(
                        "Cannot assign '%s' to variable of type '%s'.", rightType.toString(), leftType.toString()
                )));
            }
            return;
        }

        if (!leftType.equals(rightType)) {
            addReport(newError(assignStmt, String.format(
                    "Cannot assign '%s' to variable of type '%s'.", rightType.toString(), leftType.toString()
            )));
        }
    }

    private int getArrayDepth(JmmType type) {
        int depth = 0;

        while (type.isArray()) {
            depth++;
            type = type.asArray().itemType();
        }

        return depth;
    }
}