grammar Javamm;

@header {
    package pt.up.fe.comp2026;
}

CLASS : 'class' ;
INT : 'int' ;
BOOLEAN : 'boolean' ;
STRING : 'string' ;
VOID : 'void' ;
DOUBLE : 'double' ;
FLOAT : 'float' ;
STATIC : 'static' ;
RETURN : 'return' ;
PACKAGE: 'package';
IMPORT: 'import';
PUBLIC: 'public';
PRIVATE: 'private';
PROTECTED: 'protected';

INTEGER : '0' | [1-9][0-9]* ;
BOOL : 'true' | 'false' ;
ID : [a-zA-Z$_][a-zA-Z0-9_$]* ;

WS : [ \t\n\r\f]+ -> skip ;

SINGLE_COMMENT: '//' ~[\r\n]*-> skip;
BLOCK_COMMENT : '/*' .*? '*/' -> skip;

program
    : packageDecl importDecl* classNode=classDecl EOF
    ;

importDecl:
    IMPORT path+=ID ('.' path+= ID)+ ';' #ImportStat
    ;

//package is mandatory
packageDecl
    : PACKAGE path += ID ('.' path +=ID)* ';' #PackageStat
    ;

classDecl
    : CLASS name=ID ('extends' extname=ID)?
        '{'
        (varDecl | methodDecl)*
        '}'
    ;

varDecl
    : typeNode = type name=ID ('=' expr)?  ';'
    ;

param
    : typeNode = type name=ID
;

params
    : (param (',' param)*)?
;

type
    : type '[' ']'  #Array
    | name = INT    #Int
    | name = BOOLEAN   #Boolean
    | name = STRING #String
    | name = VOID   #Void
    | name = DOUBLE #Double
    | name = FLOAT  #Float
    | name = ID    #ID
    ;

methodDecl locals[boolean isStatic=false]
    : (visibility=(PUBLIC|PRIVATE|PROTECTED))? (STATIC {$isStatic=true;})?
        returnType = type name=ID
        '(' parameters += params ')'
        '{' varDecl* stmt* '}'
    ;

stmt
    : '{' (stmt)* '}' #Stmt_Block
    | ifExpr elseExpr? #If_Stmt
    | 'do' stmt 'while' '(' expr ')' ';' #DoWhile_Stmt
    | 'while' '(' expr ')' stmt #While_Stmt
    | 'for' '(' (var = ID '=' expr)? ';' expr? ';' (var = ID '=' expr)? ')' stmt #For_Stmt
    | expr ';' #Single_Stmt
    | var = ID ('[' expr ']')* '=' expr ';' #Assign_Stmt
    | RETURN (expr)? ';' #Return_Stmt
    ;

ifExpr
    : 'if' '(' expr ')' stmt
    ;

elseExpr
    : 'else' stmt
    ;

expr
    : '(' expr ')' #Parenthesis_Expr
    | 'new' name=ID '(' (expr (',' expr)* )? ')' #New_Object
    | 'new' 'int' '[' ']' '{' (expr (',' expr)* )? '}' #New_Array
    | 'new' 'int' '[' ']' (empty+='[' ']')* #New_Empty_Array_Invalid
    | 'new' 'int' '[' expr ']' (filled+='[' expr ']')* (empty+='[' ']')* #New_Empty_Array
    | 'this' #This
    | expr '.' name=ID #Access_Object
    | expr '[' expr ']' #Access_Array
    | expr '.' 'length' #Length
    | name=ID '(' (expr (',' expr)* )? ')' #Function_Call
    | expr '.' name=ID '(' (expr (',' expr)* )? ')' #Function_Call
    | '!' expr #Negation
    | op=('++' | '--' | '+' | '-') expr #Unary_Op
    | expr op=('*' | '/' | '%') expr #Binary_Op
    | expr op=('+' | '-') expr #Binary_Op
    | expr op=('>' | '<' | '>=' | '<=') expr #Binary_Op
    | expr op=('==' | '!=') expr #Binary_Op
    | expr op='&&' expr #Binary_Op
    | expr op='||' expr #Binary_Op
    | value=INTEGER #IntegerLiteral
    | value=BOOL #BooleanLiteral
    | name=ID #VarRefExpr
    ;



