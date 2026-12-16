within CRML.Units.SI;

operator record ComplexVoltage = Complex(redeclare CRML.Units.SI.Voltage re, redeclare CRML.Units.SI.Voltage im) "Complex electrical voltage" annotation(Documentation(info = "
## Copyright © EDF 2026 - CurrentYear   
## CRML Modelica Library Version 1.0   
    "), version = "1.0");