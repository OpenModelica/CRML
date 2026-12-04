within CRML.Units.SI;

operator record ComplexPower = Complex(redeclare ActivePower re, redeclare ReactivePower im) "Complex electrical power" annotation(Documentation(info = "
## Copyright © EDF 2026 - CurrentYear   
## CRML Modelica Library Version 1.0   
    "), version = "1.0");