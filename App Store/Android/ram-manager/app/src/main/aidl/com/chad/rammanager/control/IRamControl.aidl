package com.chad.rammanager.control;
interface IRamControl {
 String readLimit() = 1;
 String writeLimit(int limit) = 2;
 String clearLimit() = 3;
 String diagnostics() = 4;
 void destroy() = 16777114;
}