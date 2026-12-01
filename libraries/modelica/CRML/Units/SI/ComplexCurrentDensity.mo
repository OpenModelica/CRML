within CRML.Units.SI;

operator record ComplexCurrentDensity = Complex(redeclare CRML.Units.SI.CurrentDensity re, redeclare CRML.Units.SI.CurrentDensity im) "Complex electrical current density" annotation(Documentation(info = "
## Copyright © EDF 2026 - CurrentYear   
## CRML Modelica Library Version 1.0   
    "), version = "1.0");