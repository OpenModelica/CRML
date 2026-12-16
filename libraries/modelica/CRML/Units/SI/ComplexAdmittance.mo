within CRML.Units.SI;

operator record ComplexAdmittance = Complex(redeclare Conductance re, redeclare Susceptance im) "Complex electrical admittance" annotation(Documentation(info = "
## Copyright © EDF 2026 - CurrentYear   
## CRML Modelica Library Version 1.0   
    "), version = "1.0");