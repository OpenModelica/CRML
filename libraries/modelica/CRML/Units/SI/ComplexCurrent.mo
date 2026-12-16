within CRML.Units.SI;

operator record ComplexCurrent = Complex(redeclare CRML.Units.SI.Current re, redeclare CRML.Units.SI.Current im) "Complex electrical current" annotation(Documentation(info = "
## Copyright © EDF 2026 - CurrentYear   
## CRML Modelica Library Version 1.0   
    "), version = "1.0");