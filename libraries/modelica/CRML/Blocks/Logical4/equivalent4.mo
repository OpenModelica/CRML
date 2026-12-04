within CRML.Blocks.Logical4;
function equivalent4 "Boolean4 equivalent operator"
        import CRML.ETL.Types.Boolean4;
        input Boolean4 x1;
        input Boolean4 x2;
        output Boolean4 y;
algorithm
        y := and4(implies4(x1, x2), implies4(x2, x1));
annotation(
    Documentation(info = "
## Copyright © EDF 2026 - CurrentYear   
## CRML Modelica Library Version 1.0   
    "),
    version = "1.0");
end equivalent4;
