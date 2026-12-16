within CRML.Units.SI;

operator record ComplexCurrentSlope = Complex(redeclare CRML.Units.SI.CurrentSlope re, redeclare CRML.Units.SI.CurrentSlope im) "Complex current slope" annotation(Documentation(info = "
## Copyright © EDF 2026 - CurrentYear   
## CRML Modelica Library Version 1.0   
    "), version = "1.0");