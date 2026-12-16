within CRML.Units.SI;

operator record ComplexImpedance = Complex(redeclare Resistance re, redeclare Reactance im) "Complex electrical impedance" annotation(Documentation(info = "
## Copyright © EDF 2026 - CurrentYear   
## CRML Modelica Library Version 1.0   
    "), version = "1.0");