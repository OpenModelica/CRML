within CRML.Blocks.Logical3;

function not3 "Boolean3 not operator"
        import CRML.ETL.Types.Boolean3;
        input Boolean3 x;
        output Boolean3 y;
      algorithm
        y := Logical3.TruthTables.not3[Integer(x)];
      annotation(
    Documentation(info = "
## Copyright © EDF 2026 - CurrentYear   
## CRML Modelica Library Version 1.0   
    "),
    version = "1.0");
end not3;