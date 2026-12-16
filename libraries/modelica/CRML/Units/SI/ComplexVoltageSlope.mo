within CRML.Units.SI;

operator record ComplexVoltageSlope = Complex(redeclare CRML.Units.SI.VoltageSlope re, redeclare CRML.Units.SI.VoltageSlope im) "Complex voltage slope" annotation(Documentation(info = "
## Copyright © EDF 2026 - CurrentYear   
## CRML Modelica Library Version 1.0   
    "), version = "1.0");