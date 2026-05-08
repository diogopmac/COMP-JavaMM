package pt.up.fe.comp2026.optimization;

import pt.up.fe.comp.jmm.ast.AJmmNode;
import pt.up.fe.comp.jmm.ast.AJmmVisitor;
import pt.up.fe.comp.jmm.ast.JmmNode;
import pt.up.fe.comp.jmm.ast.JmmNodeImpl;
import pt.up.fe.comp2026.jmm.ast.JmmKind;

public class ConstantFoldingVisitor extends AJmmVisitor<Void, JmmNode> {
    boolean changed = false;

    @Override
    protected void buildVisitor(){
        addVisit(JmmKind.INTEGER_LITERAL, this::visitIntegerLiteral);
        addVisit(JmmKind.BINARY_OP, this::visitBinaryOp);
        setDefaultVisit(this::visitDefault);
    }

    private JmmNode visitDefault(JmmNode node, Void unused) {
        for (int i = 0; i < node.getNumChildren(); i++) {
            var child = visit(node.getChild(i));
            node.setChild(child, i);
        }
        return node;
    }

    private JmmNode visitIntegerLiteral(JmmNode node, Void unused) {
        return node;
    }

    private JmmNode visitBinaryOp(JmmNode node, Void unused) {
        var left = visit(node.getChild(0));
        var right = visit(node.getChild(1));

        node.setChild(left, 0);
        node.setChild(right, 1);

        if (JmmKind.INTEGER_LITERAL.check(left) && JmmKind.INTEGER_LITERAL.check(right)){
            int leftVal = Integer.parseInt(left.get("value"));
            int rightVal = Integer.parseInt(right.get("value"));
            String op = node.get("op");

            try {
                int result = evaluate(leftVal, rightVal, op);
                changed = true;

                var optimisedNode = new JmmNodeImpl(JmmKind.INTEGER_LITERAL);
                optimisedNode.put("value", String.valueOf(result));
                return optimisedNode;
            } catch (Exception e) {
                return node;
            }
        }

        return node;
    }

    private int evaluate(int left, int right, String op) {
        return switch (op) {
            case "+" -> left + right;
            case "-" -> left - right;
            case "*" -> left * right;
            case "/" -> left / right;
            case "%" -> left % right;
            default -> throw new RuntimeException("Unknown operator: " + op);
        };
    }

}
